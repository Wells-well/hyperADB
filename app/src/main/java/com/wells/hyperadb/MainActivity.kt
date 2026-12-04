package com.wells.hyperadb

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.NavigationRailValue
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCtx.ctx = applicationContext
        Logs.init(applicationContext)
        Snapshot.init(applicationContext)
        setContent { MiuixTheme { HyperAdbApp() } }
    }
}

private object AppCtx {
    lateinit var ctx: Context
}

private object Shell {
    fun su(cmd: String, timeoutSec: Long = 10): Pair<Int, String> = try {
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

    fun isRoot(): Boolean = su("id", 10).second.contains("uid=0")

    fun prop(key: String): String = su("getprop $key", 6).second.trim()
}

private object Logs {
    val lines = mutableStateListOf<String>()
    private val handler = Handler(Looper.getMainLooper())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var file: File? = null

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "hyperadb.log")
    }

    fun add(line: String) {
        val text = "${fmt.format(Date())}  $line"
        handler.post {
            lines.add(text)
            if (lines.size > 600) lines.removeAt(0)
        }
        Thread {
            try {
                file?.appendText(text + "\n")
            } catch (_: Exception) {
            }
        }.start()
    }

    fun clear() {
        handler.post { lines.clear() }
        Thread {
            try {
                file?.writeText("")
            } catch (_: Exception) {
            }
        }.start()
    }

    fun fileText(): String = try {
        file?.readText().orEmpty()
    } catch (e: Exception) {
        ""
    }

    fun export(onResult: (Boolean, String) -> Unit) {
        Thread {
            val src = file ?: run {
                onResult(false, "日志文件不存在")
                return@Thread
            }
            if (!src.exists()) {
                src.parentFile?.mkdirs()
                src.writeText(lines.joinToString("\n"))
            }
            val name = "hyperadb-log-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt"
            val dst = "/sdcard/Download/$name"
            val (code, out) = Shell.su("cp \"${src.absolutePath}\" \"$dst\" && echo ok", 15)
            if (code == 0) onResult(true, dst) else onResult(false, out.ifEmpty { "导出失败" })
        }.start()
    }
}

private object Snapshot {
    const val EMPTY = "EMPTY"
    private const val KEY = "snap_v2"
    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())

    val props = listOf(
        "persist.sys.multiple.split.max_stages",
        "persist.sys.multiple.split.algorithm",
        "persist.sys.background_blur_supported",
        "persist.sys.background_blur_supported_overlay",
        "persist.sys.computility.cpulevel",
        "persist.sys.computility.gpulevel",
        "persist.sys.computility.version",
        "persist.sys.computilityV2.cpulevel",
        "persist.sys.computilityV2.gpulevel",
        "persist.sys.computilityV2.devicelevel",
        "persist.sys.computilityV2.version"
    )

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("hyperadb_store", Context.MODE_PRIVATE)
    }

    fun hasSnapshot(): Boolean = prefs.getString(KEY, null)?.isNotBlank() == true

    fun raw(): String? = prefs.getString(KEY, null)

    fun take(onDone: (Boolean) -> Unit) {
        Thread {
            val sb = StringBuilder()
            props.forEach { key ->
                val v = Shell.prop(key)
                sb.append(key).append("=").append(if (v.isEmpty()) EMPTY else v).append("\n")
            }
            prefs.edit().putString(KEY, sb.toString()).apply()
            handler.post { onDone(true) }
        }.start()
    }

    fun restore(onResult: (String) -> Unit) {
        Thread {
            val blob = prefs.getString(KEY, null)
            val cmds = StringBuilder()
            if (blob.isNullOrBlank()) {
                props.forEach { cmds.append("setprop ").append(it).append(" 0\n") }
            } else {
                blob.lines().filter { it.contains("=") }.forEach { line ->
                    val key = line.substringBefore("=").trim()
                    val value = line.substringAfter("=").trim()
                    if (key.isEmpty()) return@forEach
                    if (value == EMPTY) {
                        cmds.append("setprop ").append(key).append(" 0\n")
                    } else {
                        cmds.append("setprop ").append(key).append(" \"").append(value).append("\"\n")
                    }
                }
            }
            cmds.append("echo done")
            val (code, out) = Shell.su(cmds.toString(), 25)
            onResult(if (code == 0) "已按快照恢复\n$out" else "恢复出错\n$out")
        }.start()
    }
}

private data class DeviceInfo(
    val tablet: Boolean,
    val name: String,
    val version: String,
    val sdk: String,
    val arch: String
)

private fun readDeviceInfo(ctx: Context): DeviceInfo {
    val sdk = Build.VERSION.SDK_INT.toString()
    val name = (Build.MODEL ?: "").ifBlank { "未知设备" }
    val version = (Build.DISPLAY ?: "").ifBlank { Build.VERSION.RELEASE ?: "未知" }
    val arch = Build.SUPPORTED_ABIS.joinToString(" / ")
    val tablet = ctx.resources.configuration.smallestScreenWidthDp >= 600
    return DeviceInfo(tablet, name, version, sdk, arch)
}

private object FeatureState {
    var split by mutableStateOf(false)
    var blur by mutableStateOf(false)
    var cpu by mutableStateOf<String?>(null)
    var gpu by mutableStateOf<String?>(null)

    fun refresh() {
        Thread {
            val sp = (Shell.prop("persist.sys.multiple.split.max_stages").toIntOrNull() ?: 0) > 2
            val bl = Shell.prop("persist.sys.background_blur_supported") == "true"
            val c = Shell.prop("persist.sys.computility.cpulevel")
            val g = Shell.prop("persist.sys.computility.gpulevel")
            Handler(Looper.getMainLooper()).post {
                split = sp
                blur = bl
                cpu = c.ifEmpty { null }
                gpu = g.ifEmpty { null }
            }
        }.start()
    }
}

private data class RunResult(val ok: Boolean, val title: String, val body: String, val kind: Int = 2)

private data class Step(val title: String, val cmd: String)

/* ---------- 功能步骤（按设备类型区分） ---------- */

private fun splitSteps(): List<Step> = listOf(
    Step("设置多分屏上限", "setprop persist.sys.multiple.split.max_stages 6"),
    Step("设置多分屏排布算法", "setprop persist.sys.multiple.split.algorithm 6"),
    Step(
        "校验属性",
        "echo max_stages=$(getprop persist.sys.multiple.split.max_stages); echo algorithm=$(getprop persist.sys.multiple.split.algorithm)"
    )
)

private fun tabletBlurSteps(): List<Step> = listOf(
    Step(
        "开启背景模糊支持",
        "setprop persist.sys.background_blur_supported true; setprop persist.sys.background_blur_supported_overlay \"\""
    ),
    Step(
        "设置 CPU / GPU 等级为 6",
        "setprop persist.sys.computility.cpulevel 6; setprop persist.sys.computility.gpulevel 6; setprop persist.sys.computility.version 2025"
    ),
    Step(
        "设置 V2 设备等级为 4",
        "setprop persist.sys.computilityV2.cpulevel 4; setprop persist.sys.computilityV2.gpulevel 4; setprop persist.sys.computilityV2.devicelevel 4; setprop persist.sys.computilityV2.version 2026"
    ),
    Step(
        "校验属性",
        "echo blur=$(getprop persist.sys.background_blur_supported); echo cpulevel=$(getprop persist.sys.computility.cpulevel); echo devicelevel=$(getprop persist.sys.computilityV2.devicelevel)"
    )
)

// 手机端只写模糊开关，不碰 computility 等平板参数，避免污染
private fun phoneBlurSteps(): List<Step> = listOf(
    Step("开启背景模糊支持", "setprop persist.sys.background_blur_supported true"),
    Step("校验属性", "echo blur=$(getprop persist.sys.background_blur_supported)")
)

private fun blurSteps(isTablet: Boolean): List<Step> = if (isTablet) tabletBlurSteps() else phoneBlurSteps()

private fun stepsFor(kind: Int, isTablet: Boolean): List<Step> = when (kind) {
    0 -> splitSteps()
    else -> blurSteps(isTablet)
}

private fun featureTitle(kind: Int): String = when (kind) {
    0 -> "多分屏"
    else -> "高级材质"
}

/* ---------- 导航 ---------- */

private data class NavItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val navItems = listOf(
    NavItem("概览", Icons.Filled.Home),
    NavItem("执行", Icons.Filled.PlayArrow),
    NavItem("恢复", Icons.Filled.Refresh),
    NavItem("设置", Icons.Filled.Settings)
)

@Composable
private fun HyperAdbApp() {
    val ctx = LocalContext.current
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val info = remember { readDeviceInfo(ctx) }

    var page by remember { mutableStateOf(0) }
    var detail by remember { mutableStateOf(-1) }
    var result by remember { mutableStateOf<RunResult?>(null) }
    var confirmReboot by remember { mutableStateOf(false) }
    var rootOk by remember { mutableStateOf<Boolean?>(null) }

    fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    fun requireRoot(action: () -> Unit) {
        if (rootOk == true) action() else toast("无 Root 权限，请先在 Root 管理器中授权")
    }

    LaunchedEffect(Unit) {
        FeatureState.refresh()
        while (true) {
            val ok = Shell.isRoot()
            rootOk = ok
            if (ok) break
            delay(2500)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        val hp = if (compact) 12.dp else 20.dp

        val backdrop = rememberLayerBackdrop()

        Box(Modifier.fillMaxSize().background(colorScheme.background)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (isTablet) 96.dp else 0.dp,
                        bottom = if (isTablet) 0.dp else 104.dp
                    )
                    .layerBackdrop(backdrop)
            ) {
                when (page) {
                    0 -> OverviewPage(
                        info = info,
                        isTablet = isTablet,
                        rootOk = rootOk,
                        hp = hp,
                        onExport = { doExport(ctx) { msg -> toast(msg) } },
                        onRecheck = { rootOk = null }
                    )

                    1 -> if (detail < 0) ExecListPage(
                        isTablet = isTablet,
                        rootOk = rootOk,
                        hp = hp,
                        onOpen = { detail = it },
                        onRun = { kind ->
                            requireRoot {
                                runFeature(kind, isTablet) { r -> result = r; FeatureState.refresh() }
                            }
                        }
                    ) else FeatureDetailPage(
                        kind = detail,
                        isTablet = isTablet,
                        rootOk = rootOk,
                        hp = hp,
                        onBack = { detail = -1 },
                        onResult = { r -> result = r },
                        onRun = { kind ->
                            requireRoot {
                                runFeature(kind, isTablet) { r -> result = r; FeatureState.refresh() }
                            }
                        }
                    )

                    2 -> RestorePage(
                        hp = hp,
                        rootOk = rootOk,
                        onRestore = {
                            requireRoot {
                                runRestore { r -> result = r; FeatureState.refresh() }
                            }
                        },
                        onSnapshot = {
                            Snapshot.take { ok ->
                                Logs.add("快照完成: $ok")
                                result = RunResult(ok, if (ok) "快照已保存" else "快照失败", "当前属性值已记录，可用于恢复")
                            }
                        }
                    )

                    else -> SettingsPage(
                        hp = hp,
                        rootOk = rootOk,
                        isTablet = isTablet,
                        onExport = { doExport(ctx) { msg -> toast(msg) } },
                        onApply = { cpu, gpu ->
                            requireRoot {
                                applyCustomLevels(cpu, gpu, isTablet) { r -> result = r; FeatureState.refresh() }
                            }
                        }
                    )
                }
            }
            LiquidNav(
                isTablet = isTablet,
                backdrop = backdrop,
                selected = page,
                onSelect = { page = it; detail = -1 },
                modifier = Modifier.align(if (isTablet) Alignment.CenterStart else Alignment.BottomCenter)
            )
        }

        result?.let { r ->
            LogDialog(
                r = r,
                kind = r.kind,
                isTablet = isTablet,
                onClose = { result = null },
                onRunBlur = {
                    result = null
                    requireRoot { runFeature(1, isTablet) { r2 -> result = r2; FeatureState.refresh() } }
                },
                onRunSplit = {
                    result = null
                    requireRoot { runFeature(0, isTablet) { r2 -> result = r2; FeatureState.refresh() } }
                },
                onRestore = {
                    result = null
                    requireRoot { runRestore { r2 -> result = r2; FeatureState.refresh() } }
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
                message = "配置需要重启设备才能生效，现在重启吗？",
                confirmText = "重启",
                onConfirm = {
                    confirmReboot = false
                    Thread {
                        val (code, out) = Shell.su("reboot")
                        Logs.add("重启设备 → $out")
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

/* ---------- 导出日志 ---------- */

private fun doExport(ctx: Context, toast: (String) -> Unit) {
    Logs.export { ok, msg ->
        Handler(Looper.getMainLooper()).post {
            if (ok) toast("已导出到 $msg") else toast("导出失败：$msg")
        }
    }
}

/* ---------- 执行逻辑 ---------- */

private fun runStep(tag: String, cmd: String, kind: Int, onResult: (RunResult) -> Unit) {
    Logs.add("$tag → $cmd")
    Thread {
        if (!Shell.isRoot()) {
            Handler(Looper.getMainLooper()).post {
                onResult(
                    RunResult(
                        false,
                        "无 Root 权限",
                        "请先在 Root 管理器中授权本应用（KernelSU / Magisk / APatch），然后重试。",
                        3
                    )
                )
            }
            return@Thread
        }
        val (code, out) = Shell.su(cmd)
        Logs.add(out.ifEmpty { "(无输出)" })
        Handler(Looper.getMainLooper()).post {
            onResult(
                if (code == 0) RunResult(true, "$tag：成功", out, kind)
                else RunResult(false, "$tag：失败（exit $code）", out, kind)
            )
        }
    }.start()
}

private fun runSequence(tag: String, steps: List<Step>, kind: Int, onResult: (RunResult) -> Unit) {
    Thread {
        if (!Shell.isRoot()) {
            Handler(Looper.getMainLooper()).post {
                onResult(
                    RunResult(
                        false,
                        "无 Root 权限",
                        "请先在 Root 管理器中授权本应用（KernelSU / Magisk / APatch），然后重试。",
                        3
                    )
                )
            }
            return@Thread
        }
        // 执行前快照（只保留首次原始快照，避免覆盖已改后的值）
        if (!Snapshot.hasSnapshot()) {
            val sb = StringBuilder()
            Snapshot.props.forEach { key ->
                val v = Shell.prop(key)
                sb.append(key).append("=").append(if (v.isEmpty()) Snapshot.EMPTY else v).append("\n")
            }
            Snapshot.take { }
        }
        val log = StringBuilder()
        var ok = true
        steps.forEachIndexed { i, step ->
            val (code, out) = Shell.su(step.cmd)
            val line = "${i + 1}. ${step.title} [exit $code] ${out.ifEmpty { "(无输出)" }}"
            Logs.add(line)
            log.append(line).append("\n")
            if (code != 0) ok = false
        }
        Handler(Looper.getMainLooper()).post {
            onResult(
                RunResult(
                    ok,
                    if (ok) "$tag：全部成功" else "$tag：存在失败步骤",
                    log.toString().trim(),
                    kind
                )
            )
        }
    }.start()
}

private fun runFeature(kind: Int, isTablet: Boolean, onResult: (RunResult) -> Unit) {
    val steps = stepsFor(kind, isTablet)
    runSequence(featureTitle(kind), steps, kind, onResult)
}

private fun runRestore(onResult: (RunResult) -> Unit) {
    Logs.add("执行恢复（快照恢复）")
    Snapshot.restore { text ->
        Handler(Looper.getMainLooper()).post {
            onResult(RunResult(true, "恢复完成", text, 2))
        }
    }
}

private fun applyCustomLevels(cpu: String, gpu: String, isTablet: Boolean, onResult: (RunResult) -> Unit) {
    val cpuV = cpu.trim()
    val gpuV = gpu.trim()
    if (cpuV.isEmpty() || gpuV.isEmpty()) {
        onResult(RunResult(false, "参数不完整", "CPU / GPU 等级都要填写", 2))
        return
    }
    if (cpuV.toIntOrNull() !in 0..10 || gpuV.toIntOrNull() !in 0..10) {
        onResult(RunResult(false, "参数不合法", "等级只能是 0 - 10 的整数", 2))
        return
    }
    val cmd = buildString {
        append("setprop persist.sys.computility.cpulevel ").append(cpuV).append("; ")
        append("setprop persist.sys.computility.gpulevel ").append(gpuV)
        if (isTablet) {
            append("; setprop persist.sys.computility.version 2025")
        }
    }
    runStep("自定义等级", cmd, 2, onResult)
}

/* ---------- 页面：概览 ---------- */

@Composable
private fun OverviewPage(
    info: DeviceInfo,
    isTablet: Boolean,
    rootOk: Boolean?,
    hp: androidx.compose.ui.unit.Dp,
    onExport: () -> Unit,
    onRecheck: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        PageBar("hyperADB")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            StatusCard(rootOk, info, hp, onRecheck)

            FeatureCard(isTablet, hp)

            Card(
                Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp),
                showIndication = false
            ) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    InfoRow("系统版本", info.version)
                    InfoRow("设备名称", info.name)
                    InfoRow("安卓版本", info.sdk)
                    InfoRow("系统架构", info.arch)
                }
            }

            Card(
                Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp),
                showIndication = false
            ) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    Text(
                        "日志会记录每条命令与输出，可导出为 txt。",
                        style = textStyles.footnote2,
                        color = colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton("一键导出日志", onClick = onExport)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusCard(rootOk: Boolean?, info: DeviceInfo, hp: androidx.compose.ui.unit.Dp, onRecheck: () -> Unit) {
    val rootColor = Color(0xFFDFFAE4)
    val rootDark = Color(0xFF1A3825)
    val noColor = Color(0xFFFFE8E8)
    val noDark = Color(0xFF3A1E1E)
    val dark = colorScheme.background.luminance() < 0.5f
    val cardColor = when (rootOk) {
        true -> if (dark) rootDark else rootColor
        false -> if (dark) noDark else noColor
        else -> colorScheme.surface
    }
    val pad = if (hp < 16.dp) 18.dp else 22.dp

    Card(
        Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 8.dp),
        colors = CardDefaults.defaultColors(color = cardColor),
        showIndication = false
    ) {
        Box(Modifier.fillMaxWidth().padding(pad)) {
            Column {
                Text(
                    when (rootOk) {
                        true -> "工作中"
                        false -> "未授权"
                        else -> "检测中…"
                    },
                    style = textStyles.title1,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "hyperADB 2.0.0",
                    style = textStyles.footnote1,
                    color = colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    when (rootOk) {
                        true -> "ROOT"
                        false -> "NO ROOT"
                        else -> "检测中"
                    },
                    style = textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurfaceVariantSummary
                )
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp)) {
                Icon(
                    if (rootOk == true) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    null,
                    tint = if (rootOk == true) Color(0xFF36D167) else Color(0xFFE05A5A),
                    modifier = Modifier.size(if (hp < 16.dp) 64.dp else 84.dp)
                )
            }
        }
    }
    if (rootOk == false) {
        TextButton("重新检测 Root", onClick = onRecheck, modifier = Modifier.padding(start = hp, bottom = 4.dp))
    }
}

@Composable
private fun FeatureCard(isTablet: Boolean, hp: androidx.compose.ui.unit.Dp) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp),
        showIndication = false
    ) {
        Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
            if (isTablet) {
                InfoRow("多分屏", if (FeatureState.split) "已启用" else "未启用")
            } else {
                InfoRow("多分屏", "手机不支持")
            }
            InfoRow("高级材质", if (FeatureState.blur) "已启用" else "未启用")
            InfoRow("CPU 等级", FeatureState.cpu ?: "未设置")
            InfoRow("GPU 等级", FeatureState.gpu ?: "未设置")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = textStyles.body2, color = colorScheme.onBackground)
        Spacer(Modifier.weight(1f))
        Text(value, style = textStyles.body2, color = colorScheme.onSurfaceVariantSummary)
    }
}

/* ---------- 页面：执行列表 ---------- */

@Composable
private fun ExecListPage(
    isTablet: Boolean,
    rootOk: Boolean?,
    hp: androidx.compose.ui.unit.Dp,
    onOpen: (Int) -> Unit,
    onRun: (Int) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        PageBar("执行")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                if (isTablet) {
                    "右侧按钮直接执行；点整行查看步骤。手机端会隐藏多分屏。"
                } else {
                    "右侧按钮直接执行；点整行查看步骤。当前为手机模式：多分屏已隐藏，高级材质走手机安全参数。"
                },
                style = textStyles.footnote1,
                color = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = hp, end = hp, bottom = 6.dp)
            )
            Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
                Column {
                    if (isTablet) {
                        ArrowPreference(
                            title = "多分屏",
                            summary = "最多 6 个窗口 · 设置后重启设备生效",
                            onClick = { onOpen(0) },
                            endActions = { TextButton("执行", onClick = { onRun(0) }) }
                        )
                    } else {
                        ArrowPreference(
                            title = "多分屏（不支持）",
                            summary = "手机端参数不同，已禁用",
                            onClick = { },
                            endActions = { TextButton("执行", onClick = { }) }
                        )
                    }
                    ArrowPreference(
                        title = "高级材质",
                        summary = if (isTablet) "柔光玻璃 / 背景模糊 · 设置后重启设备生效" else "手机安全参数 · 不写平板专有属性",
                        onClick = { onOpen(1) },
                        endActions = { TextButton("执行", onClick = { onRun(1) }) }
                    )
                }
            }
            if (rootOk != true) {
                Text(
                    "当前没有 Root 权限，执行按钮不会生效；请先在 Root 管理器中授权。",
                    style = textStyles.footnote2,
                    color = Color(0xFFE05A5A),
                    modifier = Modifier.padding(horizontal = hp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------- 页面：详情 ---------- */

@Composable
private fun FeatureDetailPage(
    kind: Int,
    isTablet: Boolean,
    rootOk: Boolean?,
    hp: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onResult: (RunResult) -> Unit,
    onRun: (Int) -> Unit
) {
    val steps = stepsFor(kind, isTablet)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PageBar(featureTitle(kind), onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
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
                    "一键执行会先自动快照当前属性，再写新值，不会自动重启；重启设备需要你确认。",
                    style = textStyles.footnote2,
                    color = colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = hp, vertical = 10.dp)
                )
                if (rootOk != true) {
                    Text(
                        "当前无 Root 权限，执行按钮不生效。",
                        style = textStyles.footnote2,
                        color = Color(0xFFE05A5A),
                        modifier = Modifier.padding(horizontal = hp)
                    )
                }
                Spacer(Modifier.height(90.dp))
            }
        }

        FloatingActionButton(
            onClick = { onRun(kind) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 24.dp)
        ) {
            Text("→", style = textStyles.title2, color = colorScheme.onPrimary)
        }
    }
}

/* ---------- 页面：恢复 ---------- */

@Composable
private fun RestorePage(
    hp: androidx.compose.ui.unit.Dp,
    rootOk: Boolean?,
    onRestore: () -> Unit,
    onSnapshot: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        PageBar("恢复")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    Text("恢复逻辑", style = textStyles.body1, fontWeight = FontWeight.Medium, color = colorScheme.onBackground)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "恢复会优先使用执行前保存的快照：\n" +
                            "· 快照里有值：写回原值\n" +
                            "· 快照里是 EMPTY：写 0 / 清空\n" +
                            "· 没有快照：按系统默认值恢复\n" +
                            "恢复完成后需要重启设备才会生效（会询问你）。",
                        style = textStyles.footnote2,
                        color = colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(14.dp))
                    TextButton("开始恢复", onClick = onRestore)
                    Spacer(Modifier.height(6.dp))
                    TextButton("保存当前快照", onClick = onSnapshot)
                    if (Snapshot.hasSnapshot()) {
                        Spacer(Modifier.height(8.dp))
                        Text("已有快照", style = textStyles.footnote2, color = Color(0xFF33C759))
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text("尚无快照（执行修改时会自动保存）", style = textStyles.footnote2, color = colorScheme.onSurfaceVariantSummary)
                    }
                    if (rootOk != true) {
                        Spacer(Modifier.height(10.dp))
                        Text("当前无 Root 权限", style = textStyles.footnote2, color = Color(0xFFE05A5A))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------- 页面：日志 ---------- */

@Composable
private fun LogPage(hp: androidx.compose.ui.unit.Dp, onExport: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("日志")
        Row(Modifier.padding(horizontal = hp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton("清空", onClick = { Logs.clear() })
            TextButton("导出", onClick = onExport)
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = hp)
                .verticalScroll(rememberScrollState())
        ) {
            if (Logs.lines.isEmpty()) {
                Text("暂无日志", style = textStyles.footnote2, color = colorScheme.onSurfaceVariantSummary)
            } else {
                Logs.lines.forEach { line ->
                    Text(
                        line,
                        style = textStyles.footnote2,
                        color = colorScheme.onBackground,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------- 页面：设置（自定义等级） ---------- */

@Composable
private fun SettingsPage(
    hp: androidx.compose.ui.unit.Dp,
    rootOk: Boolean?,
    isTablet: Boolean,
    onExport: () -> Unit,
    onApply: (String, String) -> Unit
) {
    var cpu by remember { mutableStateOf("") }
    var gpu by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        PageBar("设置")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    Text("自定义 CPU / GPU 等级", style = textStyles.body1, fontWeight = FontWeight.Medium, color = colorScheme.onBackground)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "允许输入 0 - 10，强制覆盖多分屏/高级材质写入的等级。写入前同样会自动快照。",
                        style = textStyles.footnote2,
                        color = colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(14.dp))
                    TextField(
                        value = cpu,
                        onValueChange = { cpu = it.filter { c -> c.isDigit() }.take(2) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "CPU 等级（0-10）"
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = gpu,
                        onValueChange = { gpu = it.filter { c -> c.isDigit() }.take(2) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "GPU 等级（0-10）"
                    )
                    Spacer(Modifier.height(14.dp))
                    TextButton("应用等级", onClick = { onApply(cpu, gpu) })
                    if (rootOk != true) {
                        Spacer(Modifier.height(10.dp))
                        Text("当前无 Root 权限", style = textStyles.footnote2, color = Color(0xFFE05A5A))
                    }
                }
            }
            Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("日志", style = textStyles.body1, fontWeight = FontWeight.Medium, color = colorScheme.onBackground)
                        Spacer(Modifier.weight(1f))
                        TextButton("清空", onClick = { Logs.clear() })
                        Spacer(Modifier.width(6.dp))
                        TextButton("导出", onClick = onExport)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (Logs.lines.isEmpty()) {
                        Text("暂无日志", style = textStyles.footnote2, color = colorScheme.onSurfaceVariantSummary)
                    } else {
                        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                            Logs.lines.takeLast(120).forEach { line ->
                                Text(
                                    line,
                                    style = textStyles.footnote2,
                                    color = colorScheme.onBackground,
                                    modifier = Modifier.padding(vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
            Card(Modifier.fillMaxWidth().padding(horizontal = hp, vertical = 6.dp), showIndication = false) {
                Column(Modifier.padding(if (hp < 16.dp) 14.dp else 18.dp)) {
                    Text("设备模式", style = textStyles.body1, fontWeight = FontWeight.Medium, color = colorScheme.onBackground)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isTablet) "平板模式：多分屏 + 平板参数可用" else "手机模式：隐藏多分屏，高级材质使用手机安全参数",
                        style = textStyles.footnote2,
                        color = colorScheme.onSurfaceVariantSummary
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------- 通用组件 ---------- */

@Composable
private fun PageBar(title: String, onBack: (() -> Unit)? = null) {
    TopAppBar(
        title = title,
        navigationIcon = {
            if (onBack != null) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", style = textStyles.title2, color = colorScheme.onBackground)
                }
            }
        }
    )
}

@Composable
private fun LogDialog(
    r: RunResult,
    kind: Int,
    isTablet: Boolean,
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
                    } else {
                        if (kind == 0 && !FeatureState.blur) {
                            TextButton("执行高级材质", onClick = onRunBlur)
                            Spacer(Modifier.width(10.dp))
                        } else if (kind == 1 && isTablet && !FeatureState.split) {
                            TextButton("执行多分屏", onClick = onRunSplit)
                            Spacer(Modifier.width(10.dp))
                        }
                        TextButton("恢复", onClick = onRestore)
                        Spacer(Modifier.width(10.dp))
                        TextButton("立即重启", onClick = onReboot)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(Modifier.width(480.dp)) {
            Column(Modifier.padding(24.dp)) {
                Text(title, style = textStyles.body1, color = colorScheme.onBackground, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(10.dp))
                Text(message, style = textStyles.footnote1, color = colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton("取消", onClick = onDismiss)
                    Spacer(Modifier.width(10.dp))
                    TextButton(confirmText, onClick = onConfirm)
                }
            }
        }
    }
}

/* ---------- 液态玻璃导航（可拖动） ---------- */

@Composable
private fun LiquidNav(
    isTablet: Boolean,
    backdrop: Backdrop,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val dark = colorScheme.background.luminance() < 0.5f
    val count = navItems.size
    val itemExtent = 56.dp
    val pad = 8.dp

    val anim = remember(count) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = selected.toFloat(),
            valueRange = 0f..(count - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.06f,
            onDragStarted = { },
            onDragStopped = {
                val target = targetValue.roundToInt().coerceIn(0, count - 1)
                animateToValue(target.toFloat())
                onSelect(target)
            },
            onDrag = { size, dragAmount ->
                val extent = (if (isTablet) size.height else size.width).toFloat() / count
                if (extent > 0f) {
                    val delta = if (isTablet) dragAmount.y else dragAmount.x
                    updateValue((targetValue + delta / extent).coerceIn(0f, (count - 1).toFloat()))
                }
            }
        )
    }
    LaunchedEffect(selected) {
        if (anim.targetValue != selected.toFloat()) anim.animateToValue(selected.toFloat())
    }

    val railW = 88.dp
    val railH = itemExtent * count + pad * 2
    val barW = itemExtent * count + pad * 2
    val barH = 84.dp

    Box(modifier) {
        Box(
            Modifier
                .then(if (isTablet) Modifier.width(railW).height(railH) else Modifier.width(barW).height(barH))
                .then(anim.modifier)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(34.dp) },
                    effects = {
                        vibrancy()
                        blur(16.dp.toPx())
                        lens(20.dp.toPx(), 20.dp.toPx(), chromaticAberration = true)
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default },
                    onDrawSurface = {
                        drawRect(if (dark) Color(0xFF1A1A1A).copy(alpha = 0.38f) else Color.White.copy(alpha = 0.38f))
                    }
                )
                .padding(pad)
        ) {
            // 选中玻璃滑块（跟随拖动）
            Box(
                Modifier
                    .then(
                        if (isTablet) Modifier.width(railW - pad * 2).height(itemExtent)
                        else Modifier.width(itemExtent).height(barH - pad * 2)
                    )
                    .offset {
                        IntOffset(
                            x = if (isTablet) 0 else (anim.value * itemExtent.toPx()).roundToInt(),
                            y = if (isTablet) (anim.value * itemExtent.toPx()).roundToInt() else 0
                        )
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(26.dp) },
                        effects = {
                            val p = anim.pressProgress
                            vibrancy()
                            lens(10.dp.toPx() * p, 14.dp.toPx() * p, chromaticAberration = true)
                        },
                        highlight = { Highlight.Default.copy(alpha = 0.5f + anim.pressProgress * 0.5f) },
                        onDrawSurface = {
                            drawRect(
                                if (dark) Color.White.copy(alpha = 0.10f)
                                else Color.White.copy(alpha = 0.42f)
                            )
                        }
                    )
            )
            if (isTablet) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    navItems.forEachIndexed { i, item ->
                        NavIconLabel(
                            item = item,
                            selected = i == selected,
                            extent = itemExtent,
                            onClick = {
                                onSelect(i)
                                scope.launch { anim.animateToValue(i.toFloat()) }
                            }
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    navItems.forEachIndexed { i, item ->
                        NavIconLabel(
                            item = item,
                            selected = i == selected,
                            extent = itemExtent,
                            onClick = {
                                onSelect(i)
                                scope.launch { anim.animateToValue(i.toFloat()) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconLabel(
    item: NavItem,
    selected: Boolean,
    extent: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .size(extent)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            item.icon,
            null,
            tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            item.label,
            style = textStyles.footnote2,
            color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariantSummary
        )
    }
}
