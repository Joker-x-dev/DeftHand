package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 引用标注投影测试。
 *
 * 服务端引用需要渲染为 Markdown 链接：位置可用的引用就地插入角标，位置不可用的引用汇总到
 * 文末来源列表；Gemini 的字节偏移还必须换算到字符边界，否则中文正文的角标会错位。
 *
 * @author Joker.X
 */
class ProviderCitationFormatterTest {

    /** 位置可用的引用就地插入角标。 */
    @Test
    fun `位置可用引用就地插入`() {
        val result = ProviderCitationFormatter.apply(
            text = "你好世界",
            citations = listOf(
                ProviderCitation(0, 2, "https://example.com/a", "来源A"),
            ),
        )
        assertEquals("你好 [[1]](<https://example.com/a>)世界", result)
    }

    /** 位置不可用的引用进入文末来源列表。 */
    @Test
    fun `位置不可用引用进入来源列表`() {
        val result = ProviderCitationFormatter.apply(
            text = "你好",
            citations = listOf(
                ProviderCitation(null, null, "https://example.com/a", "标题A"),
            ),
        )
        assertTrue(result.startsWith("你好"))
        assertTrue(result.contains("来源："))
        assertTrue(result.contains("[1] [标题A](<https://example.com/a>)"))
    }

    /** 非 HTTP 地址的引用被忽略。 */
    @Test
    fun `非 HTTP 地址被忽略`() {
        val result = ProviderCitationFormatter.apply(
            text = "你好",
            citations = listOf(
                ProviderCitation(0, 1, "ftp://example.com/a", "标题"),
            ),
        )
        assertEquals("你好", result)
    }

    /** 同一地址只保留一次引用。 */
    @Test
    fun `重复地址只保留一次`() {
        val result = ProviderCitationFormatter.apply(
            text = "你好世界",
            citations = listOf(
                ProviderCitation(0, 1, "https://example.com/a", "来源A"),
                ProviderCitation(2, 3, "https://example.com/a", "来源A"),
            ),
        )
        assertTrue(result.contains("[[1]]"))
        assertFalse(result.contains("[[2]]"))
        assertEquals(1, Regex("\\[\\[1\\]\\]").findAll(result).count())
    }

    /** Gemini 字节偏移换算为字符偏移。 */
    @Test
    fun `字节偏移换算为字符偏移`() {
        val annotations = buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "url_citation")
                    put("start_index", 0)
                    put("end_index", 6)
                    put("url", "https://example.com/g")
                    put("title", "G")
                },
            )
        }
        val result = ProviderCitationFormatter.applyByteOffsets("你好世界", annotations)
        assertEquals("你好 [[1]](<https://example.com/g>)世界", result)
    }

    /** 越界字节偏移视为未知位置。 */
    @Test
    fun `越界字节偏移视为未知位置`() {
        val annotations = buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "url_citation")
                    put("start_index", 0)
                    put("end_index", 9_999)
                    put("url", "https://example.com/g")
                    put("title", "G")
                },
            )
        }
        val result = ProviderCitationFormatter.applyByteOffsets("你好", annotations)
        assertTrue(result.contains("来源："))
    }

    /** 非引用类型的标注被忽略。 */
    @Test
    fun `非引用标注被忽略`() {
        val annotations: JsonArray = buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "file_citation")
                    put("url", "https://example.com/f")
                },
            )
        }
        assertEquals("你好", ProviderCitationFormatter.applyByteOffsets("你好", annotations))
    }
}
