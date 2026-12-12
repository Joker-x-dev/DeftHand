package com.joker.defthand.feature.ai.impl.state

/**
 * 网页工具设置页操作提示。
 *
 * 只承载一次保存的最终结果文案与语气，避免把提示文本塞进页面阶段状态。
 *
 * @param text 提示文本
 * @param isError 是否为失败提示
 * @author Joker.X
 */
internal data class AiWebToolSettingsNotice(
    val text: String,
    val isError: Boolean,
)
