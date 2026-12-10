package io.github.mangi.eta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    return if (isCoui) {
        this
            .background(fallbackColor, shape)
            .border(0.5.dp, borderColor, shape)
    } else {
        this.glassPanel(
            backdrop = null,
            shape = shape,
            style = GlassDefaults.style(dark),
            material = GlassTopAppBarDefaults.buttonMaterial(),
            stroke = GlassTopAppBarDefaults.buttonStroke(),
            shadow = GlassShadows.Regular,
            shading = false,
            fallback = Modifier.background(fallbackColor, shape),
        )
    }
}
