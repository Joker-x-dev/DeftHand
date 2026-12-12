package com.joker.defthand.feature.ai.impl.model
import com.joker.defthand.feature.ai.impl.component.message


/**
 * 供应商表单页提示。
 *
 * @property message 提示文本
 * @property success 是否为成功结果
 * @author Joker.X
 */
internal data class ProviderFormNotice(
    val message: String,
    val success: Boolean,
)
