package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 记忆表单校验边界。 */
class AiMemoryFormTest {
    /** 清空文档有效，末尾换行计入总行数。 */
    @Test
    fun honorsEmptyDocumentAndLineLimit() {
        assertNull(memoryDraftError(""))
        val limit = "\n".repeat(AgentMemoryRepository.MAX_LINES - 1)
        assertNull(memoryDraftError(limit))
        assertEquals(R.string.ai_memory_over_lines, memoryDraftError(limit + "\n"))
    }

    /** UTF-8 超限和单行超长分别反馈。 */
    @Test
    fun distinguishesByteLimitFromLongLine() {
        val limit = AgentMemoryRepository.MAX_CONTENT_BYTES
        assertEquals(R.string.ai_memory_over_capacity, memoryDraftError("中".repeat(limit / 3 + 1)))
        assertEquals(R.string.ai_memory_line_too_long, memoryDraftError("a".repeat(limit)))
    }
}
