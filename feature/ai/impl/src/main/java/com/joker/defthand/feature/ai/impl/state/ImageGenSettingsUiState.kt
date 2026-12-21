package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord

/**
 * AI 生图设置页阶段。
 *
 * 只表达页面读取阶段，设置本体、凭据、可关联服务商与反馈各自通过独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface ImageGenSettingsUiState {
    /** 正在读取设置与凭据。 */
    data object Loading : ImageGenSettingsUiState

    /** 设置已就绪。 */
    data object Success : ImageGenSettingsUiState

    /** 设置或凭据读取失败。 */
    data object Error : ImageGenSettingsUiState
}

/**
 * AI 生图设置页的试画状态。
 *
 * @param testing 是否正在试画
 * @param previewRecord 试画成功后的预览记录
 * @author Joker.X
 */
internal data class ImageGenSettingsFeedback(
    val testing: Boolean = false,
    val previewRecord: GeneratedImageRecord? = null,
)
