package com.kyant.backdrop.catalog.components

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule

internal val LocalLiquidSideTabBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 竖向液态玻璃导航栏（与 LiquidBottomTabs 同一套玻璃参数，方向改为竖向）。
 *
 * 选中态不再使用浮动滑块：由每个 tab 自己绘制玻璃高亮（[LocalLiquidSideTabBackdrop]），
 * 高亮和图标在同一个布局节点内，因此不存在位置偏移。
 * 拖动切换页面通过整栏的垂直拖动手势实现。
 */
@Composable
fun LiquidSideTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isLightTheme = !isSystemInDarkTheme()
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(alpha = 0.4f)
        else Color(0xFF121212).copy(alpha = 0.4f)

    var dragIndex by remember { mutableIntStateOf(-1) }

    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val density = LocalDensity.current

        Column(
            Modifier
                .width(64.dp)
                .fillMaxHeight()
                .pointerInput(tabsCount) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val h = size.height.toFloat().takeIf { it > 0f } ?: 1f
                            val idx = ((offset.y / h) * tabsCount).toInt().coerceIn(0, tabsCount - 1)
                            dragIndex = idx
                            if (idx != selectedTabIndex()) onTabSelected(idx)
                        },
                        onVerticalDrag = { change, _ ->
                            val h = size.height.toFloat().takeIf { it > 0f } ?: 1f
                            val idx = ((change.position.y / h) * tabsCount).toInt().coerceIn(0, tabsCount - 1)
                            if (idx != dragIndex) {
                                dragIndex = idx
                                onTabSelected(idx)
                            }
                        },
                        onDragEnd = { dragIndex = -1 },
                        onDragCancel = { dragIndex = -1 }
                    )
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CompositionLocalProvider(LocalLiquidSideTabBackdrop provides backdrop) {
                content()
            }
        }
    }
}
