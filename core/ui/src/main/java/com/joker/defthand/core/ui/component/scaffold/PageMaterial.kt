package com.joker.defthand.core.ui.component.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.material.toMaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider

/**
 * 页面内容录制层。
 *
 * 由 [AppScaffold] 与 MainActivity 根容器创建并通过 [layerBackdrop] 挂载到内容容器上，
 * 供弹窗、底部面板和下拉菜单在背后模糊使用。
 */
val LocalPageBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 将内容录制层同时提供为弹层材质模糊源。
 *
 * 弹窗、底部面板和下拉菜单读取 [LocalPopupMaterialBlur] 与 [LocalPanelMaterialBlur] 决定面板背景
 * 是否启用材质模糊，未提供时退回 COUI 默认不透明底色。录制层与弹层的组合位置必须互不包含：
 * 弹层采样录制层，录制层不能再录制弹层自身。
 *
 * @param backdrop 内容录制层，为空、应用关闭模糊或运行时 Shader 不支持时不提供模糊源。
 * @param content 需要应用材质模糊的内容。
 */
@Composable
fun ProvidePageMaterial(
    backdrop: LayerBackdrop?,
    content: @Composable () -> Unit,
) {
    val blurProvider = rememberBlurProvider(backdrop)
    CompositionLocalProvider(
        LocalPageBackdrop provides backdrop,
        LocalPopupMaterialBlur provides blurProvider,
        LocalPanelMaterialBlur provides blurProvider,
    ) {
        content()
    }
}

/**
 * 创建弹层材质模糊提供者。
 *
 * 提供者只负责把调用方给出的模糊参数绘制到目标形状内，
 * 具体使用弹窗、面板还是菜单的模糊预设由调用方决定。
 *
 * @param backdrop 内容录制层
 * @return 弹层材质模糊提供者，[backdrop] 为空、应用关闭模糊或 Shader 不支持时返回 null
 */
@Composable
private fun rememberBlurProvider(backdrop: LayerBackdrop?): MaterialBlurProvider? {
    val blurEnabled = LocalAppSettings.current.enableBlur
    return remember(backdrop, blurEnabled) {
        val activeBackdrop = backdrop?.takeIf { blurEnabled && isRuntimeShaderSupported() }
        if (activeBackdrop != null) {
            MaterialBlurProvider { spec, shape ->
                Modifier.couiMaterialBlur(
                    backdrop = activeBackdrop,
                    style = spec.toMaterialBlurStyle(),
                    shape = shape,
                )
            }
        } else {
            null
        }
    }
}
