package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 网页工具设置。
 *
 * 承载网页搜索后端、正文读取参数与浏览器页面开关：抓取超时、单次正文上限，以及工具导航网页时
 * 是否自动打开浏览器页面。搜索使用内置免配置实现，不需要填写服务地址或凭据；正文读取使用内置
 * 静态抓取。可选值只包含已实现的实现，[openBrowserPageOnUse] 默认关闭：新装用户不会被工具导航
 * 抢占界面。
 *
 * 数值区间与默认值都是持久化格式的一部分，重命名或调整会改变已保存设置的含义。
 *
 * @param searchBackend 网页搜索服务实现
 * @param fetchTimeoutSeconds 网页抓取超时秒数
 * @param fetchMaxChars 单次返回的正文最大字符数
 * @param openBrowserPageOnUse 工具导航网页时是否自动打开浏览器页面，默认关闭
 * @author Joker.X
 */
@Serializable
data class AiWebToolSettings(
    val searchBackend: AiWebSearchBackend = DEFAULT_SEARCH_BACKEND,
    val fetchTimeoutSeconds: Int = DEFAULT_FETCH_TIMEOUT_SECONDS,
    val fetchMaxChars: Int = DEFAULT_FETCH_MAX_CHARS,
    val openBrowserPageOnUse: Boolean = false,
) {

    /**
     * 收敛超时与正文上限。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): AiWebToolSettings = copy(
        fetchTimeoutSeconds = fetchTimeoutSeconds.coerceIn(MIN_FETCH_TIMEOUT_SECONDS, MAX_FETCH_TIMEOUT_SECONDS),
        fetchMaxChars = fetchMaxChars.coerceIn(MIN_FETCH_MAX_CHARS, MAX_FETCH_MAX_CHARS),
    )

    companion object {

        /** 默认网页搜索服务实现。 */
        val DEFAULT_SEARCH_BACKEND = AiWebSearchBackend.DUCKDUCKGO_HTML

        /** 默认抓取超时秒数。 */
        const val DEFAULT_FETCH_TIMEOUT_SECONDS = 20

        /** 抓取超时下限。 */
        const val MIN_FETCH_TIMEOUT_SECONDS = 5

        /** 抓取超时上限。 */
        const val MAX_FETCH_TIMEOUT_SECONDS = 60

        /** 默认单次正文上限。 */
        const val DEFAULT_FETCH_MAX_CHARS = 12_000

        /** 单次正文下限。 */
        const val MIN_FETCH_MAX_CHARS = 2_000

        /** 单次正文上限。 */
        const val MAX_FETCH_MAX_CHARS = 40_000

        /** 未保存设置时使用的默认值。 */
        val DEFAULT = AiWebToolSettings()
    }
}

/**
 * 网页工具设置的 JSON 编解码。
 *
 * 解码容忍未知字段与缺失字段，非法 JSON 或非法枚举回落默认设置；编码前统一收敛数值区间，
 * 避免异常取值进入运行期。已删除的搜索服务地址与凭据属于未知字段，读取时直接忽略。
 *
 * @author Joker.X
 */
internal object AiWebToolSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        // 新增字段不破坏旧版本读取。
        ignoreUnknownKeys = true
        // 非法枚举取值回落到字段默认值。
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 网页工具设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: AiWebToolSettings): String =
        json.encodeToString(AiWebToolSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 网页工具设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiWebToolSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiWebToolSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
