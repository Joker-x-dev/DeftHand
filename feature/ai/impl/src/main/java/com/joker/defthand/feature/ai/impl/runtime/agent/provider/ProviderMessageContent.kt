package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 消息正文提取。
 *
 * 同一份会话消息在不同协议下的正文表示不同：纯文本、文本片段数组或自定义结构。
 * 此处把三种表示统一折算为文本，供系统指令合并与历史修复使用。
 *
 * @param content 消息的 content 字段
 * @return 折算后的正文文本，无文本内容时为空字符串
 * @author Joker.X
 */
internal fun providerMessageText(content: JsonElement?): String =
    when (content) {
        null, is JsonNull -> ""
        is JsonPrimitive -> content.contentOrNull.orEmpty()
        is JsonArray -> buildString {
            content.forEach { item ->
                val part = item as? JsonObject ?: return@forEach
                val type = part.stringValue("type")
                if (type == null || type !in TEXT_CONTENT_TYPES) return@forEach
                if (isNotEmpty()) append('\n')
                append(part.stringValue("text").orEmpty())
            }
        }
        is JsonObject -> content.toString()
    }

/** 可参与文本折算的内容片段类型。 */
private val TEXT_CONTENT_TYPES = setOf("text", "input_text", "output_text")
