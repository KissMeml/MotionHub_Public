package com.haifeng.motionhub.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

@Composable
internal fun MotionSettingsTheme(content: @Composable () -> Unit) {
    MiuixTheme(
        colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}

/**
 * 顶栏模糊采样底图。miuix-blur 依赖 API 33+ 的 RuntimeShader，低版本返回 null 并回退纯色顶栏。
 */
@Composable
internal fun rememberMotionBlurBackdrop(): LayerBackdrop? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

/**
 * miuix 风格顶栏渐进模糊（参考 miuix-main 示例 BlurredBar 的 Progressive 模式）：
 * 模糊从顶栏顶部向底部逐渐减弱，并叠加一层半透明表面色。
 * 所有页面常驻启用，不再依赖列表滚动进度，内容滚到顶栏下方即可看到虚化效果。
 */
@Composable
internal fun MotionBlurredTopBar(
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val blurActive = blurEnabled && backdrop != null
    Box {
        if (blurActive) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        gradient = ProgressiveBlur.Top.copy(curve = 2.2f),
                        blurRadius = 10f,
                        colors = BlurDefaults.blurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(alpha = 0.3f)),
                            ),
                        ),
                    ),
            )
        }
        content()
    }
}

/** 满屏 45 度倾斜水印。 */
@Composable
internal fun FullScreenWatermark() {
    val dark = isSystemInDarkTheme()
    val color = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)
    val text = "免费模块 请勿倒卖\n请勿进行违法违规行为"
    val measurer = rememberTextMeasurer()
    val layout = remember(text, color) {
        measurer.measure(
            text,
            TextStyle(color = color, fontSize = 15.sp, textAlign = TextAlign.Center),
        )
    }
    val textCenter = Offset(layout.size.width / 2f, layout.size.height / 2f)
    Canvas(Modifier.fillMaxSize()) {
        val stepX = maxOf(190.dp.toPx(), layout.size.width + 80.dp.toPx())
        val stepY = maxOf(140.dp.toPx(), layout.size.height + 90.dp.toPx())
        var row = 0
        var y = stepY / 2f
        while (y < size.height + stepY) {
            var x = if (row % 2 == 0) stepX / 2f else stepX
            while (x < size.width + stepX) {
                val pivot = Offset(x, y)
                rotate(-45f, pivot) {
                    drawText(layout, topLeft = pivot - textCenter)
                }
                x += stepX
            }
            y += stepY
            row++
        }
    }
}
