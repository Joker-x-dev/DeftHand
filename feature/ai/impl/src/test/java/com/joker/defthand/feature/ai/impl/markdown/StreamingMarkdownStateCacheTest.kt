package com.joker.defthand.feature.ai.impl.markdown

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 流式状态分区测试。
 *
 * 覆盖同一消息的正文与思考解析会话隔离、终态文档互不污染，以及仍在流式输出的区域在回收时被保留。
 *
 * @author Joker.X
 */
class StreamingMarkdownStateCacheTest {

    @Test
    fun bodyAndThinkingUseDistinctCacheKeysAndStates() {
        val cache = StreamingMarkdownStateCache()

        val body = cache.getOrCreate("msg-1")
        val thinking = cache.getOrCreate("msg-1", StreamingMarkdownRegion.Thinking)

        assertEquals("msg-1", streamingMarkdownCacheKey("msg-1", StreamingMarkdownRegion.Body))
        assertEquals("msg-1-thinking", streamingMarkdownCacheKey("msg-1", StreamingMarkdownRegion.Thinking))
        assertTrue(body !== thinking)
        assertSame(body, cache.getOrCreate("msg-1", StreamingMarkdownRegion.Body))
        assertSame(thinking, cache.getOrCreate("msg-1", StreamingMarkdownRegion.Thinking))
    }

    @Test
    fun bodyAndThinkingSnapshotsDoNotContaminateEachOther() {
        val cache = StreamingMarkdownStateCache()
        val body = cache.getOrCreate("msg-2")
        val thinking = cache.getOrCreate("msg-2", StreamingMarkdownRegion.Thinking)

        // 两个区域同时输出：正文解析正文，思考解析思考，快照不能互相覆盖。
        parseInto(body, "正文回答")
        parseInto(thinking, "思考过程")

        assertEquals("正文回答", body.snapshot?.originalSource)
        assertEquals("思考过程", thinking.snapshot?.originalSource)
        assertNotNull(body.snapshot?.completedDocumentFor("正文回答"))
        assertNull(body.snapshot?.completedDocumentFor("思考过程"))
        assertNotNull(thinking.snapshot?.completedDocumentFor("思考过程"))
    }

    @Test
    fun completedThinkingSnapshotIsNotReusedForBody() {
        val cache = StreamingMarkdownStateCache()
        val body = cache.getOrCreate("msg-3")
        val thinking = cache.getOrCreate("msg-3", StreamingMarkdownRegion.Thinking)

        parseInto(thinking, "只有思考")

        // 正文状态从未收到目标时不能借用思考的终态文档。
        assertNull(body.snapshot)
        assertEquals("只有思考", thinking.snapshot?.originalSource)
    }

    @Test
    fun discardUnusedKeepsStreamingRegionAndDropsEndedOne() {
        val cache = StreamingMarkdownStateCache()
        val body = cache.getOrCreate("msg-4")
        val thinking = cache.getOrCreate("msg-4", StreamingMarkdownRegion.Thinking)

        // 正文已结束、思考仍在输出：只保留思考状态键。
        cache.discardUnused(
            setOf(streamingMarkdownCacheKey("msg-4", StreamingMarkdownRegion.Thinking)),
        )

        assertNull(cache.get("msg-4"))
        assertSame(thinking, cache.get("msg-4", StreamingMarkdownRegion.Thinking))
        assertNull(body.snapshot)
    }

    @Test
    fun attachedStateIsKeptUntilDetached() {
        val cache = StreamingMarkdownStateCache()
        val state = cache.getOrCreate("msg-5")

        state.attachContent()
        cache.discardUnused(emptySet())
        assertSame(state, cache.get("msg-5"))

        state.detachContent()
        cache.discardUnused(emptySet())
        assertNull(cache.get("msg-5"))
        assertFalse(state.isAttachedToContent)
    }

    /**
     * 解析一份终态内容到指定流式状态。
     *
     * @param state 目标状态
     * @param content 内容
     * @author Joker.X
     */
    private fun parseInto(state: StreamingMarkdownState, content: String) {
        runBlocking {
            state.parseTargets.send(StreamingMarkdownTarget(content, isStreaming = false))
            state.parseTargets.close()
            val parser = StreamingGfmParserSession()
            consumeStreamingMarkdownTargets(
                targets = state.parseTargets,
                parse = { target -> parser.parse(target.content, isComplete = !target.isStreaming) },
                publish = { snapshot -> state.snapshot = snapshot },
            )
        }
    }
}
