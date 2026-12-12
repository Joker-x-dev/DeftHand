package com.joker.defthand.feature.ai.impl.runtime.browser

import java.util.Locale

import com.joker.defthand.feature.ai.impl.runtime.web.WebToolException
import com.joker.defthand.feature.ai.impl.runtime.web.WebUrlValidator
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器动作的定位与取值校验。
 *
 * 选择器、坐标与地址的校验集中在此：坐标必须成对出现且非负，选择器有长度上限，
 * 地址必须能通过 [WebUrlValidator] 的 HTTP(S) 校验，否则转换为浏览器失败原因码。
 *
 * @author Joker.X
 */

/**
 * 校验选择器。
 *
 * @param selector 原始选择器
 * @param required 是否必填
 * @return 去空白后的选择器，未提供且非必填时为 null
 * @throws BrowserFailure 必填但缺失或超长时
 * @author Joker.X
 */
internal fun validatedSelector(selector: String?, required: Boolean): String? {
    val value = selector?.trim()?.takeIf { text -> text.isNotEmpty() }
    if (value == null) {
        if (required) throw BrowserFailure("INVALID_ARGUMENTS", "缺少 CSS selector")
        return null
    }
    if (value.length > MAX_SELECTOR_CHARS) {
        throw BrowserFailure("INVALID_ARGUMENTS", "CSS selector 超过 " + MAX_SELECTOR_CHARS + " 个字符")
    }
    return value
}

/**
 * 解析点击或输入的定位方式。
 *
 * @param request 动作请求
 * @return 定位参数
 * @throws BrowserFailure 坐标不完整或选择器与坐标都缺失时
 * @author Joker.X
 */
internal fun resolveTarget(request: BrowserActionRequest): BrowserTarget {
    val selector = validatedSelector(request.selector, required = false)
    val hasX = request.coordinateX != null
    val hasY = request.coordinateY != null
    if (hasX != hasY) {
        throw BrowserFailure("INVALID_ARGUMENTS", "coordinate_x 与 coordinate_y 必须同时提供")
    }
    if (selector == null && !hasX) {
        throw BrowserFailure("INVALID_ARGUMENTS", "需要 selector 或 coordinate_x/coordinate_y")
    }
    if (hasX && (request.coordinateX!! < 0 || request.coordinateY!! < 0)) {
        throw BrowserFailure("INVALID_ARGUMENTS", "coordinate_x 与 coordinate_y 必须是非负整数")
    }
    return BrowserTarget(
        selector = selector,
        coordinateX = request.coordinateX,
        coordinateY = request.coordinateY,
    )
}

/** 显式 scheme 识别规则。 */
private val SCHEME_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

/**
 * 校验并规范化浏览器地址。
 *
 * 模型给出的地址省略 scheme 时补全为 https，再交给网页地址校验。
 *
 * @param rawUrl 原始地址
 * @return 规范化后的 HTTP(S) 地址
 * @throws BrowserFailure 地址不是合法 HTTP(S) 地址时
 * @author Joker.X
 */
internal fun browserUrl(rawUrl: String): String = try {
    val trimmed = rawUrl.trim()
    // 模型经常省略 scheme；工具侧补成 https 后再走严格校验。
    val normalized = if (SCHEME_PATTERN.containsMatchIn(trimmed)) trimmed else "https://" + trimmed
    WebUrlValidator.validate(normalized).toString()
} catch (failure: WebToolException) {
    throw BrowserFailure(failure.code, failure.message ?: "网址无效")
}

/**
 * 元素定位参数。
 *
 * @param selector CSS selector
 * @param coordinateX 视口 X 坐标
 * @param coordinateY 视口 Y 坐标
 * @author Joker.X
 */
internal data class BrowserTarget(
    val selector: String?,
    val coordinateX: Int?,
    val coordinateY: Int?,
)

/** 文本起始偏移上限。 */
internal const val MAX_TEXT_OFFSET = 200_000

/** 文本字符数下限。 */
internal const val MIN_TEXT_CHARS = 256

/** 默认滚动像素。 */
internal const val DEFAULT_SCROLL_AMOUNT = 600

/** 滚动像素上限。 */
internal const val MAX_SCROLL_AMOUNT = 5_000

/** 滚动后等待页面稳定毫秒数。 */
internal const val SCROLL_SETTLE_MS = 200L

/** 动作后等待页面稳定毫秒数。 */
internal const val POST_ACTION_SETTLE_MS = 250L

/** 元素轮询间隔。 */
internal const val SELECTOR_POLL_MS = 250L

/** 默认等待元素超时。 */
internal const val DEFAULT_SELECTOR_TIMEOUT_MS = 5_000L

/** 最小等待元素超时。 */
internal const val MIN_SELECTOR_TIMEOUT_MS = 500L

/** 最大等待元素超时。 */
internal const val MAX_SELECTOR_TIMEOUT_MS = 30_000L

/** 选择器长度上限。 */
internal const val MAX_SELECTOR_CHARS = 1_024