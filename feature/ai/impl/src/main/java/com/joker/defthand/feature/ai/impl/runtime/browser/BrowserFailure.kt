package com.joker.defthand.feature.ai.impl.runtime.browser
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 浏览器操作失败。
 *
 * 原因码与工具执行层的浏览器系列一致，由会话统一转换为工具失败载荷；
 * [status] 只在需要区分超时、取消等状态时使用，说明文本不包含网页正文。
 *
 * @param code 稳定的失败原因码
 * @param message 面向模型的失败说明
 * @param status 结果状态，默认 error
 * @author Joker.X
 */
internal class BrowserFailure(
    val code: String,
    override val message: String,
    val status: String = "error",
) : RuntimeException(message)
