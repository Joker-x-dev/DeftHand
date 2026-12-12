package com.joker.defthand.feature.rule.api.selector

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/**
 * 选择器诊断与格式化测试。
 *
 * 编辑模式会在用户输入过程中持续调用诊断与格式化，因此需要同时保证两件事：
 * 真实规则语料全部判定为合法且格式化幂等，非法输入能够定位到具体字符区间。
 *
 * @author Joker.X
 */
class SelectorDiagnosticsTest {

    @Test
    fun realSelectorCorpusIsAllValid() {
        val selectors = readCorpus()
        assertTrue(selectors.size > 1000, "选择器语料应包含足够样本")

        val failures = selectors.mapNotNull { source ->
            SelectorDiagnostics.diagnose(source)?.let { diagnostic -> "$source -> ${diagnostic.message}" }
        }

        assertEquals(emptyList(), failures.take(10), "真实语料中不应出现非法选择器")
    }

    @Test
    fun formatIsIdempotentOnRealSelectorCorpus() {
        val selectors = readCorpus()

        val unstable = selectors.mapNotNull { source ->
            val formatted = SelectorDiagnostics.format(source)
            when {
                formatted == null -> "$source -> 格式化失败"
                SelectorDiagnostics.diagnose(formatted) != null ->
                    "$source -> 格式化结果非法：$formatted"
                SelectorDiagnostics.format(formatted) != formatted ->
                    "$source -> 格式化不幂等：$formatted"
                else -> null
            }
        }

        assertEquals(emptyList(), unstable.take(10), "格式化必须稳定且幂等")
    }

    @Test
    fun missingBracketIsReportedWithPosition() {
        val diagnostic = assertNotNull(SelectorDiagnostics.diagnose("[text=\"立即下载\""))

        assertTrue(diagnostic.message.isNotBlank(), "非法选择器必须给出可读错误")
        assertNotNull(diagnostic.range, "非法选择器必须能定位到字符区间")
        assertTrue(diagnostic.range.start >= 0, "定位下标不应为负")
    }

    @Test
    fun unknownPropertyIsReportedAsTypeError() {
        val diagnostic = assertNotNull(SelectorDiagnostics.diagnose("[notAProperty=1]"))

        assertTrue(diagnostic.isTypeError, "未知属性应判定为类型错误")
        assertNotNull(diagnostic.range, "类型错误同样需要定位信息")
    }

    @Test
    fun blankSelectorIsNotAnError() {
        // 未填写选择器由页面自行提示，诊断层不把空文本当作语法错误。
        assertNull(SelectorDiagnostics.diagnose(""))
        assertNull(SelectorDiagnostics.diagnose("   "))
        assertNull(SelectorDiagnostics.format("[text=\"a\"]")?.let { SelectorDiagnostics.diagnose(it) })
    }

    @Test
    fun invalidSelectorCannotBeFormatted() {
        assertNull(SelectorDiagnostics.format("[text=\"未闭合\""), "非法选择器不应返回格式化结果")
    }

    @Test
    fun tokenizeCoversWholeSelector() {
        val source = "@[vid=\"iv_close\"][clickable=true] < FrameLayout"
        val tokens = SelectorDiagnostics.tokenize(source)

        assertTrue(tokens.isNotEmpty(), "分词结果不应为空")
        assertEquals(0, tokens.first().start, "首个词元应从下标 0 开始")
        assertEquals(source.length, tokens.last().end, "末个词元应覆盖到文本结尾")
    }

    /**
     * 读取真实选择器语料。
     *
     * @return 选择器文本列表
     * @author Joker.X
     */
    private fun readCorpus(): List<String> {
        val stream = checkNotNull(
            SelectorDiagnosticsTest::class.java.getResourceAsStream("/gkd-selectors.json"),
        ) { "缺少选择器语料 gkd-selectors.json" }
        val text = stream.bufferedReader().use { it.readText() }
        return Json.decodeFromString(text)
    }
}
