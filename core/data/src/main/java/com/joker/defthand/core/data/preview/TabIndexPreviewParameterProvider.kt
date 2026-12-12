package com.joker.defthand.core.data.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

/**
 * 双标签页预览参数提供者。
 *
 * 以 `selectedTab` 下标驱动的双标签页面（模型管理、执行通道等）默认只预览第一个标签，
 * 第二个标签的布局在开发期看不到；本提供者给出两个下标，使预览覆盖全部标签。
 *
 * @author Joker.X
 */
class TabIndexPreviewParameterProvider : PreviewParameterProvider<Int> {

    /** 第一个与第二个标签。 */
    override val values: Sequence<Int>
        get() = sequenceOf(0, 1)
}
