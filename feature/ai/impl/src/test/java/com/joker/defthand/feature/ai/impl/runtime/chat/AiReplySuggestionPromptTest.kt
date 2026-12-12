package com.joker.defthand.feature.ai.impl.runtime.chat

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 推荐回复提示词与输出清洗测试。
 *
 * 覆盖 JSON 数组解析、代码围栏兼容、序号与项目符号剥离、条数与长度收敛、空内容判定；
 * 清洗结果直接决定界面标签文案，必须在模型输出不规范时仍保持可读。
 *
 * @author Joker.X
 */
class AiReplySuggestionPromptTest {

    /** 标准 JSON 数组按顺序解析。 */
    @Test
    fun `解析标准 JSON 数组`() {
        val suggestions = AiReplySuggestionPrompt.sanitize("""["换成更短的版本","把步骤整理成清单"]""")
        assertEquals(listOf("换成更短的版本", "把步骤整理成清单"), suggestions)
    }

    /** 兼容代码围栏与数组前后说明。 */
    @Test
    fun `兼容代码围栏与说明文字`() {
        val raw = "结果如下：\n\n```json\n[\"继续追问细节\", \"换一种做法\"]\n```"
        val suggestions = AiReplySuggestionPrompt.sanitize(raw)
        assertEquals(listOf("继续追问细节", "换一种做法"), suggestions)
    }

    /** 模型直接按行输出时退化为行解析，并剥离序号与项目符号。 */
    @Test
    fun `按行解析时剥离序号与项目符号`() {
        val raw = "1. 继续优化一下\n- 再举一个例子\n• 换一个更短的版本"
        val suggestions = AiReplySuggestionPrompt.sanitize(raw)
        assertEquals(listOf("继续优化一下", "再举一个例子", "换一个更短的版本"), suggestions)
    }

    /** 最多保留三条并去重。 */
    @Test
    fun `最多保留三条建议并去重`() {
        val raw = """["一","二","二","三","四"]"""
        val suggestions = AiReplySuggestionPrompt.sanitize(raw)
        assertEquals(listOf("一", "二", "三"), suggestions)
    }

    /** 超长建议按上限截断，不包含换行。 */
    @Test
    fun `超长建议截断且保持单行`() {
        val raw = """["很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议很长的建议"]"""
        val suggestions = AiReplySuggestionPrompt.sanitize(raw)
        assertEquals(1, suggestions.size)
        assertTrue(suggestions.first().length <= 40)
        assertTrue('\n' !in suggestions.first())
    }

    /** 无有效内容时返回空列表。 */
    @Test
    fun `无有效内容返回空列表`() {
        assertTrue(AiReplySuggestionPrompt.sanitize("").isEmpty())
        assertTrue(AiReplySuggestionPrompt.sanitize("null").isEmpty())
        assertTrue(AiReplySuggestionPrompt.sanitize("[]").isEmpty())
    }

    /** 用户与助手内容都为空时不构造请求片段。 */
    @Test
    fun `对话内容为空不构造片段`() {
        assertNull(AiReplySuggestionPrompt.buildSnippet("", "  "))
    }

    /** 片段包含双方内容并标注角色。 */
    @Test
    fun `片段包含双方内容`() {
        val snippet = AiReplySuggestionPrompt.buildSnippet("帮我搜索", "已经打开搜索页")
        assertEquals(true, snippet?.contains("User: 帮我搜索"))
        assertEquals(true, snippet?.contains("Assistant: 已经打开搜索页"))
    }
}
