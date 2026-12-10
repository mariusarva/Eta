package io.github.mangi.eta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.data.model.AppearanceUiStyle
import io.github.mangi.eta.ui.app.LocalUiStyle
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 输入栏所有操作键的统一视觉直径（圆钮直径 / 胶囊高度）。
 *
 * 之前各键各用一套数字：附件与麦克风 34dp、暂停与发送 28dp、审批 28dp，
 * 尺寸不同会连带材质表现不同。统一到一个值后，材质、描边、阴影的几何条件一致。
 */
internal val ChatInputControlVisualSize = 26.dp

/**
 * 输入栏所有操作键的统一命中区。
 *
 * 视觉 26dp + 左右各 4dp → 相邻键的视觉间距固定 8dp。
 * 之前取 36dp 时实际间距 10dp，一行五颗键看着太散；34dp 既收紧又保住可点面积。
 */
internal val ChatInputControlHitSize = 34.dp

/** 输入栏所有操作键圆内的统一字形尺寸。 */
internal val ChatInputControlGlyphSize = 15.dp

/**
 * 输入栏胶囊/圆钮的统一材质。
 *
 * 底必须由这一层不透明填充（[fallbackColor] 经 [solidOver] 合成）保证，
 * 玻璃只叠质感：宽胶囊的高光会被面积摊薄，若底也依赖半透明容器色，
 * 大面积下就会看起来「背景丢了」。
 */
@Composable
internal fun Modifier.glassCapsule(
    shape: GlassShape,
    fallbackColor: Color,
    borderColor: Color,
): Modifier {
    val isCoui = LocalUiStyle.current == AppearanceUiStyle.COUI
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val solid = fallbackColor.solidOver(MiuixTheme.colorScheme.surface)
    return this
        .background(solid, shape)
        .then(
            if (isCoui) {
                Modifier.border(0.5.dp, borderColor, shape)
            } else {
                Modifier.glassPanel(
                    backdrop = null,
                    shape = shape,
                    style = GlassDefaults.style(dark),
                    material = GlassTopAppBarDefaults.buttonMaterial(),
                    stroke = GlassTopAppBarDefaults.buttonStroke(),
                    shadow = GlassShadows.Regular,
                    shading = false,
                    fallback = Modifier,
                )
            },
        )
}

/**
 * 输入栏胶囊/圆钮的统一底色。
 *
 * 不能直接用 `surfaceContainer`：浅色主题下它可能与 `surface` 相等，
 * 铺在输入框卡片上就是白上铺白，看起来正是「背景丢了」。
 * 这里改成与卡片底（浅色 F5F6F8）明确区分的一档：浅色取纯白，深色取高一级容器色。
 */
@Composable
internal fun chatInputControlSurface(): Color {
    val colors = MiuixTheme.colorScheme
    return if (colors.surface.luminance() < 0.5f) colors.surfaceContainerHigh else Color.White
}

/** 带透明度的容器色先合成到底色上，避免填充层本身也是半透明。 */
private fun Color.solidOver(base: Color): Color =
    if (alpha >= 0.999f) this else compositeOver(base)
