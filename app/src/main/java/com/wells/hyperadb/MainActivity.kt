package com.wells.hyperadb

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.NavigationRailValue
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MiuixTheme { HyperAdbApp() } }
    }
}

private data class RunResult(val ok: Boolean, val title: String, val body: String, val kind: Int = 2)

private object Shell {
    fun su(cmd: String, timeoutSec: Long = 8): Pair<Int, String> = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val sb = StringBuilder()
        val reader = Thread {
            try {
                p.inputStream.bufferedReader().use { r -> sb.append(r.readText()) }
            } catch (_: Exception) {
            }
        }
        reader.start()
        val done = p.waitFor(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
        if (!done) {
            p.destroyForcibly()
            reader.interrupt()
            -2 to "timeout: no root granted"
        } else {
            reader.join(800)
            p.exitValue() to sb.toString().trim()
        }
    } catch (e: Exception) {
        -1 to ("ERR: " + e.message)
    }

    fun exec(cmd: List<String>): String = try {
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
        out
    } catch (e: Exception) {
        ""
    }

    fun managers(): String {
        val out = exec(listOf("pm", "list", "packages"))
        val found = linkedSetOf<String>()
        if (out.contains("me.weishu.kernelsu")) found.add("KernelSU")
        if (out.contains("com.rifsxd.ksunext")) found.add("KernelSU Next")
        if (out.contains("com.sukisu") || out.contains("io.github.sukisu")) found.add("SukiSU")
        if (out.contains("com.topjohnwu.magisk")) found.add("Magisk")
        if (out.contains("me.bmax.apatch")) found.add("APatch")
        return if (found.isEmpty()) "no root manager" else found.joinToString(" / ")
    }

    fun isRoot(): Boolean = su("id", 8).second.contains("uid=0")
}

private object Logs {
    val lines = mutableStateListOf<String>()
    private val handler = Handler(Looper.getMainLooper())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    fun add(line: String) = handler.post {
        lines.add("${fmt.format(Date())}  $line")
        if (lines.size > 400) lines.removeAt(0)
    }
    fun clear() = handler.post { lines.clear() }
}

private object FeatureState {
    var split by mutableStateOf(false)
    var blur by mutableStateOf(false)

    fun refresh() {
        Thread {
            val sp = (Shell.su("getprop persist.sys.multiple.split.max_stages").second.toIntOrNull() ?: 0) > 2
            val bl = Shell.su("getprop persist.sys.background_blur_supported").second == "true"
            Handler(Looper.getMainLooper()).post {
                split = sp
                blur = bl
            }
        }.start()
    }
}

private data class Step(val title: String, val cmd: String)

private val splitSteps = listOf(
    Step("设置多分屏上限为 6", "setprop persist.sys.multiple.split.max_stages 6"),
    Step("设置多分屏排布算法为 6", "setprop persist.sys.multiple.split.algorithm 6"),
    Step("校验属性是否写入", "echo max_stages=$(getprop persist.sys.multiple.split.max_stages); echo algorithm=$(getprop persist.sys.multiple.split.algorithm)")
)

private val blurSteps = listOf(
    Step("开启背景模糊支持", "setprop persist.sys.background_blur_supported true; setprop persist.sys.background_blur_supported_overlay \"\""),
    Step("设置 CPU / GPU 等级为 6", "setprop persist.sys.computility.cpulevel 6; setprop persist.sys.computility.gpulevel 6; setprop persist.sys.computility.version 2025"),
    Step("设置 V2 设备等级为 4", "setprop persist.sys.computilityV2.cpulevel 4; setprop persist.sys.computilityV2.gpulevel 4; setprop persist.sys.computilityV2.devicelevel 4; setprop persist.sys.computilityV2.version 2026"),
    Step("校验属性是否写入", "echo blur=$(getprop persist.sys.background_blur_supported); echo cpulevel=$(getprop persist.sys.computility.cpulevel); echo devicelevel=$(getprop persist.sys.computilityV2.devicelevel)")
)

private const val RESTORE_CMD =
    "settings put global enable_freeform_support 0; " +
        "settings put global force_resizable_activities 0; " +
        "setprop persist.sys.background_blur_supported \"\"; " +
        "setprop persist.sys.background_blur_supported_overlay \"\"; " +
        "setprop persist.sys.computility.cpulevel 4; " +
        "setprop persist.sys.computility.gpulevel 4; " +
        "setprop persist.sys.computilityV2.cpulevel 2; " +
        "setprop persist.sys.computilityV2.gpulevel 2; " +
        "setprop persist.sys.computilityV2.devicelevel 2; " +
        "setprop persist.sys.multiple.split.max_stages \"\"; " +
        "setprop persist.sys.multiple.split.algorithm \"\"; echo restored"

private data class NavItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val navItems = listOf(
    NavItem("概览", Icons.Filled.Home),
    NavItem("执行", Icons.Filled.PlayArrow),
    NavItem("恢复", Icons.Filled.Refresh),
    NavItem("日志", Icons.Filled.List)
)

@Composable
private fun HyperAdbApp() {
    var page by remember { mutableStateOf(0) }
    var detail by remember { mutableStateOf(-1) }
    var result by remember { mutableStateOf<RunResult?>(null) }
    var confirmReboot by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().background(colorScheme.background)) {
            val railState = rememberNavigationRailState(NavigationRailValue.Expanded)
            NavigationRail(
                state = railState,
                color = colorScheme.surface,
                expandContentDescription = "展开",
                collapseContentDescription = "收起",
            ) {
                navItems.forEachIndexed { i, item ->
                    NavigationRailItem(
                        selected = i == page,
                        onClick = { page = i; detail = -1 },
                        icon = item.icon,
                        label = item.label
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (page) {
                    0 -> OverviewPage()
                    1 -> if (detail < 0) ExecListPage(
                        onOpen = { detail = it },
                        onRun = { kind -> runFeature(kind) { r -> result = r } }
                    ) else FeatureDetailPage(detail, onBack = { detail = -1 }) { r ->
                        result = r
                    }
                    2 -> RestorePage { r -> result = r }
                    else -> LogPage()
                }

            }
        }

        result?.let { r ->
            LogDialog(
                r = r,
                kind = r.kind,
                onClose = { result = null },
                onRunBlur = {
                    result = null
                    runFeature(1) { r2 -> result = r2 }
                },
                onRestore = {
                    result = null
                    runStep("执行恢复", RESTORE_CMD, 2) { r2 -> result = r2 }
                },
                onRunSplit = {
                    result = null
                    runFeature(0) { r2 -> result = r2 }
                },
                onReboot = {
                    result = null
                    confirmReboot = true
                }
            )
        }
        if (confirmReboot) {
            ConfirmDialog(
                title = "重启设备",
                message = "配置需要重启才能生效，现在重启吗？",
                confirmText = "重启",
                onConfirm = {
                    confirmReboot = false
                    Thread {
                        val (code, out) = Shell.su("reboot")
                        Logs.add("重启系统 → $out")
                        Handler(Looper.getMainLooper()).post {
                            result = if (code == 0) RunResult(true, "已发送重启", out.ifEmpty { "设备正在重启" })
                            else RunResult(false, "重启失败", out)
                        }
                    }.start()
                },
                onDismiss = { confirmReboot = false }
            )
        }
    }
}

/* ---------------- 顶部栏 ---------------- */

@Composable
private fun PageBar(title: String, onBack: (() -> Unit)? = null) {
    TopAppBar(
        title = title,
        navigationIcon = {
            if (onBack != null) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", style = textStyles.title2, color = colorScheme.onBackground)
                }
            }
        }
    )
}

/* ---------------- 执行列表 ---------------- */

@Composable
private fun ExecListPage(onOpen: (Int) -> Unit, onRun: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("执行")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "右侧按钮直接执行对应代码；点整行查看步骤",
                style = textStyles.footnote1,
                color = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            )
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), showIndication = false) {
                Column {
                    ArrowPreference(
                        title = "多分屏",
                        summary = "最多 6 个窗口 · 设置后重启生效",
                        onClick = { onOpen(0) },
                        endActions = {
                            TextButton("执行", onClick = { onRun(0) })
                        }
                    )
                    ArrowPreference(
                        title = "高级材质",
                        summary = "柔光玻璃 / 背景模糊 · 设置后重启生效",
                        onClick = { onOpen(1) },
                        endActions = {
                            TextButton("执行", onClick = { onRun(1) })
                        }
                    )
                }
            }
        }
    }
}

/* ---------------- 详情 ---------------- */

@Composable
private fun FeatureDetailPage(kind: Int, onBack: () -> Unit, onResult: (RunResult) -> Unit) {
    val steps = if (kind == 0) splitSteps else blurSteps
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PageBar(if (kind == 0) "多分屏" else "高级材质", onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), showIndication = false) {
                    Column {
                        steps.forEachIndexed { i, step ->
                            ArrowPreference(
                                title = "${i + 1}. ${step.title}",
                                summary = null,
                                onClick = { runStep("第 ${i + 1} 步", step.cmd, kind, onResult) },
                                endActions = {
                                    TextButton("执行", onClick = { runStep("第 ${i + 1} 步", step.cmd, kind, onResult) })
                                }
                            )
                        }
                    }
                }

                Text(
                    "一键执行只写属性，不会自动重启；重启按钮在右下角，执行成功后才出现。",
                    style = textStyles.footnote2,
                    color = colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                Spacer(Modifier.height(80.dp))
            }
        }

        FloatingActionButton(
            onClick = { runSequence("一键执行", steps, kind, onResult) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 24.dp)
        ) { ArrowIcon(colorScheme.onPrimary) }
    }
}

private fun runFeature(kind: Int, onResult: (RunResult) -> Unit) {
    val steps = if (kind == 0) splitSteps else blurSteps
    runSequence(if (kind == 0) "多分屏" else "高级材质", steps, kind) { r -> onResult(r); FeatureState.refresh() }
}

/* ---------------- 弹窗 ---------------- */

@Composable
private fun LogDialog(
    r: RunResult,
    kind: Int,
    onClose: () -> Unit,
    onRunBlur: () -> Unit,
    onRunSplit: () -> Unit,
    onRestore: () -> Unit,
    onReboot: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Card(Modifier.width(560.dp)) {
            Column(Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape)
                            .background(if (r.ok) Color(0xFF33C759) else Color(0xFFF15A5A))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(r.title, style = textStyles.body1, color = colorScheme.onBackground, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.surfaceContainer)
                        .padding(14.dp)
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            r.body.ifEmpty { "(无输出)" },
                            style = textStyles.footnote2,
                            color = colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (kind == 3) {
                        TextButton("知道了", onClick = onClose)
                    } else if (kind == 0 && !FeatureState.blur) {
                        TextButton("执行高级材质", onClick = onRunBlur)
                        Spacer(Modifier.width(10.dp))
                    } else if (kind == 1 && !FeatureState.split) {
                        TextButton("执行多分屏", onClick = onRunSplit)
                        Spacer(Modifier.width(10.dp))
                    }
                    TextButton("恢复执行", onClick = onRestore)
                    Spacer(Modifier.width(10.dp))
                    TextButton("立即重启", onClick = onReboot)
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String, message: String, confirmText: String,
    onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(Modifier.width(480.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = textStyles.body1, color = colorScheme.onBackground, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                Text(message, style = textStyles.footnote1, color = colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton("取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    TextButton(confirmText, onClick = onConfirm)
                }
            }
        }
    }
}

/* ---------------- 执行逻辑 ---------------- */

private fun runStep(tag: String, cmd: String, kind: Int, onResult: (RunResult) -> Unit) {
    Logs.add("$tag → $cmd")
    Thread {
        if (!Shell.isRoot()) {
            Handler(Looper.getMainLooper()).post {
                onResult(RunResult(false, "未获得 Root 权限", "请先在 Root 管理器中激活 hyperADB（KernelSU / Magisk / APatch），然后重试。", 3))
            }
            return@Thread
        }
        val (code, out) = Shell.su(cmd)
        Logs.add(out.ifEmpty { "(无输出)" })
        Handler(Looper.getMainLooper()).post {
            onResult(if (code == 0) RunResult(true, "$tag：成功", out, kind) else RunResult(false, "$tag：失败（exit $code）", out, kind))
        }
    }.start()
}

private fun runSequence(tag: String, steps: List<Step>, kind: Int, onResult: (RunResult) -> Unit) {
    Thread {
        if (!Shell.isRoot()) {
            Handler(Looper.getMainLooper()).post {
                onResult(RunResult(false, "未获得 Root 权限", "请先在 Root 管理器中激活 hyperADB（KernelSU / Magisk / APatch），然后重试。", 3))
            }
            return@Thread
        }
        val sb = StringBuilder()
        var ok = true
        steps.forEachIndexed { i, step ->
            Logs.add("$tag ${i + 1}/${steps.size} → ${step.cmd}")
            val (code, out) = Shell.su(step.cmd)
            if (code != 0) ok = false
            sb.append("${i + 1}. ${step.title}\n${out.ifEmpty { "(无输出)" }}\n\n")
            Logs.add(out.ifEmpty { "(无输出)" })
        }
        Handler(Looper.getMainLooper()).post {
            onResult(RunResult(ok, if (ok) "$tag：全部成功" else "$tag：存在失败步骤", sb.toString().trim(), kind))
        }
    }.start()
}

/* ---------------- 页面 ---------------- */

@Composable
private fun OverviewPage() {
    var retry by remember { mutableStateOf(0) }
    var rootState by remember { mutableStateOf<Int?>(null) }
    var manager by remember { mutableStateOf("检测中…") }

    LaunchedEffect(retry) {
        manager = Shell.managers()
        repeat(8) {
            val ok = Shell.isRoot()
            rootState = if (ok) 1 else 0
            if (ok) {
                FeatureState.split = (Shell.su("getprop persist.sys.multiple.split.max_stages").second.toIntOrNull() ?: 0) > 2
                FeatureState.blur = Shell.su("getprop persist.sys.background_blur_supported").second == "true"
                return@LaunchedEffect
            }
            delay(1500)
        }
    }

    val dark = isSystemInDarkTheme()
    val active = rootState == 1
    val cardColor = when {
        rootState == null -> colorScheme.surfaceContainer
        active -> if (dark) Color(0xFF1A3825) else Color(0xFFDFFAE4)
        else -> if (dark) Color(0xFF3A1E1E) else Color(0xFFFFE8E8)
    }
    val fg = if (dark) Color.White else Color(0xFF10240F)
    val sub = if (active) {
        if (dark) Color(0xFFB8E8C5) else Color(0xFF164A29)
    } else {
        if (dark) Color(0xFFFFB4B4) else Color(0xFF7A1F1F)
    }

    Column(Modifier.fillMaxSize()) {
        PageBar("hyperADB")
        Column(
            Modifier
                .fillMaxSize()
                .pointerInput(retry) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onVerticalDrag = { change, amount ->
                            dragged += amount
                            change.consume()
                        },
                        onDragEnd = { if (dragged > 160f) retry += 1 }
                    )
                }
                .verticalScroll(rememberScrollState())
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                colors = CardDefaults.defaultColors(color = cardColor),
                showIndication = false
            ) {
                Box(Modifier.fillMaxWidth().height(168.dp)) {
                    Icon(
                        imageVector = if (active) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        modifier = Modifier
                            .size(110.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = 27.dp, y = 31.dp),
                        tint = if (active) Color(0xFF36D167) else Color(0xFFF15A5A)
                    )
                    Column(Modifier.align(Alignment.TopStart).padding(16.dp, 14.dp)) {
                        Text(
                            when (rootState) {
                                1 -> "工作中"
                                0 -> "未激活"
                                else -> "检测中…"
                            },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "hyperADB 1.8.0",
                            fontSize = 15.sp,
                            color = sub
                        )
                    }
                    Text(
                        if (active) "ROOT" else "NO ROOT",
                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp, 12.dp),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = fg
                    )
                }
            }

            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(16.dp)) {
                    InfoRow("多分屏", if (FeatureState.split) "已启用" else "未启用")
                    InfoRow("高级材质", if (FeatureState.blur) "已启用" else "未启用")
                }
            }

            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(16.dp)) {
                    InfoRow("系统版本", sysVersion())
                    InfoRow("设备名称", "${Build.MANUFACTURER} ${Build.MODEL} · ${Build.DEVICE}")
                    InfoRow("Android", "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    InfoRow("系统架构", Build.SUPPORTED_ABIS?.firstOrNull() ?: "unknown")
                }
            }

            TextButton(
                "重新检测 Root",
                onClick = { retry += 1; rootState = null; manager = "检测中…" },
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, style = textStyles.body2, color = colorScheme.onSurfaceVariantSummary)
        Text(value, style = textStyles.body2, color = colorScheme.onBackground)
    }
}

private fun sysVersion(): String {
    val (_, mi) = Shell.su("getprop ro.mi.os.version.incremental")
    return mi.ifEmpty { Build.DISPLAY }
}

@Composable
private fun RestorePage(onResult: (RunResult) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("恢复")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), showIndication = false) {
                Text(
                    "· 关闭自由窗口支持\n· 关闭背景模糊\n· CPU / GPU 等级还原为 4\n· V2 设备等级还原为 2\n· 多分屏上限与算法清空",
                    style = textStyles.body2, color = colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(16.dp)
                )
            }
            TextButton(
                "开始恢复",
                onClick = { runStep("执行恢复", RESTORE_CMD, 2, onResult) },
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun LogPage() {
    Column(Modifier.fillMaxSize()) {
        PageBar("日志")
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (Logs.lines.isEmpty()) {
                    Text("暂无日志", style = textStyles.footnote1, color = colorScheme.onSurfaceVariantSummary)
                } else {
                    Logs.lines.forEach {
                        Text(it, style = textStyles.footnote2, color = colorScheme.onBackground, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }
        TextButton("清空日志", onClick = { Logs.clear() }, modifier = Modifier.padding(start = 16.dp, bottom = 16.dp))
    }
}

/* ---------------- 图标 ---------------- */

@Composable
private fun ArrowIcon(tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.25f, h * 0.5f), Offset(w * 0.78f, h * 0.5f), strokeWidth = 2.5f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, h * 0.5f), Offset(w * 0.56f, h * 0.3f), strokeWidth = 2.5f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, h * 0.5f), Offset(w * 0.56f, h * 0.7f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }
}

@Composable
private fun RefreshIcon(tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val pad = size.width * 0.18f
        drawArc(
            color = tint, startAngle = 40f, sweepAngle = 280f, useCenter = false,
            topLeft = Offset(pad, pad),
            size = androidx.compose.ui.geometry.Size(size.width - pad * 2, size.height - pad * 2),
            style = Stroke(width = 2.5f, cap = StrokeCap.Round)
        )
        drawLine(tint, Offset(size.width * 0.78f, size.height * 0.22f), Offset(size.width * 0.78f, size.height * 0.42f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }
}
