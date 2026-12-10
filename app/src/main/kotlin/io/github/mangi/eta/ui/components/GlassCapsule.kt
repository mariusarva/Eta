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
 * 玻璃 shader 在不同直径上的高光与投影落点不同，肉眼就是「一样白但不一样厚」。
 * 统一到一个值后，材质、描边、阴影的几何条件完全一致。
 */
internal val ChatInputControlVisualSize = 26.dp

/**
 * 输入栏所有操作键的统一命中区。
 *
 * 比视觉直径大一档：可点面积接近 36dp 的最小触控目标，视觉上仍然紧凑，
 * 同时一行里所有键占位一致，不会再出现某颗键把行高单独撑起来。
 */
internal val ChatInputControlHitSize = 36.dp

/** 输入栏所有操作键圆内的统一字形尺寸。 */
internal val ChatInputControlGlyphSize = 15.dp

/**
 * 输入栏胶囊/圆钮的统一材质。
 *
 * MIUIX：静态玻璃（`backdrop = null`）。不接整页 backdrop 是有原因的——
 * 那会采样到组件自身，RenderThread 递归爆栈（项目里已有注释记着这个坑）；
 * 传 null 走静态玻璃外观（描边 + 半透明填充 + 阴影），稳定且跨页面切换不残留旧帧。
 *
 * COUI：没有玻璃体系，用不透明容器底 + 细分隔描边，与输入框卡片同一套材质。
 *
 * 之前这里试过 `primary.copy(alpha = 0.10f)`，浅色主题下铺在白底上几乎是白色，
 * 看起来像「背景丢了」；改用材质后就不再依赖主色透明度。
 */
@Composable
internal fun Modifier.glassCapsule(
    shape: GlassShape,
    fallbackColor: Color,
    borderColor: Color,
): Modifier {
    val isCoui = LocalUiStyle.current == AppearanceUiStyle.COUI
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    // 玻璃只在面积小的圆钮上靠高光显色；放到宽胶囊上，高光被面积摊薄，
    // 底色又来自半透明容器色，结果就是「面积越大越像没有背景」。
    // 所以底必须由这一层不透明填充保证，玻璃只负责叠质感。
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

