package com.joker.defthand.feature.ai.impl.state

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
 * AI 生图设置页的反馈与进行中标记。
 *
 * @param statusMessage 成功提示文案
 * @param errorMessage 失败提示文案
 * @param testing 是否正在试画
 * @param saving 是否正在保存
 * @param previewRecord 试画成功后的预览记录
 * @author Joker.X
 */
internal data class ImageGenSettingsFeedback(
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val testing: Boolean = false,
    val saving: Boolean = false,
    val previewRecord: com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord? = null,
)
