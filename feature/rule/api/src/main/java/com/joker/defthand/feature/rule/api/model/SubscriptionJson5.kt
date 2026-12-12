package com.joker.defthand.feature.rule.api.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import li.songe.json5.Json5
import li.songe.json5.Json5EncoderConfig
import com.joker.defthand.feature.rule.api.model.RawSubscription

/**
 * 订阅正文的 JSON5 编解码入口。
 *
 * 订阅文件需要与 gkd 双向互换，因此写入格式沿用 gkd 自身的配置：
 * 两空格缩进、尾逗号、单引号与非引号键名；`encodeDefaults` 保留空列表等默认值，
 * `explicitNulls` 关闭以保证未填写的可选字段不落盘。
 *
 * 编解码同时供订阅文件数据源与单元测试使用，避免两处各写一套配置后逐渐不一致。
 *
 * @author Joker.X
 */
object SubscriptionJson5 {

    /** 订阅序列化器，字段取值与 gkd 订阅文件保持一致。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** JSON5 输出格式，与 gkd 写回订阅时的缩进和尾逗号一致。 */
    private val encoderConfig = Json5EncoderConfig(indent = "  ", trailingComma = true)

    /**
     * 把订阅编码为 JSON5 文本。
     *
     * @param subscription 订阅数据
     * @return JSON5 文本
     * @author Joker.X
     */
    fun encode(subscription: RawSubscription): String {
        return Json5.encodeToString(json.encodeToJsonElement(subscription), encoderConfig)
    }

    /**
     * 把 JSON5 文本解析为订阅数据。
     *
     * @param text JSON5 文本
     * @return 订阅数据
     * @throws IllegalArgumentException 文本结构缺失必要字段时抛出
     * @author Joker.X
     */
    fun decode(text: String): RawSubscription = RawSubscription.parse(text)
}
