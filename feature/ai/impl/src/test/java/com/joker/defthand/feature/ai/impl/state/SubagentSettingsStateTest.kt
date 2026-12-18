package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSettingsDataSource
import com.joker.defthand.feature.ai.impl.runtime.subagent.newSubagentSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体设置状态测试。
 *
 * 覆盖首次读取水合、越界收敛、失败回落默认值与重试、写入先更新内存再持久化。
 */
class SubagentSettingsStateTest {

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun `首次水合读取持久化设置并收敛越界值`() = runBlocking {
        val scope = newScope()
        try {
            val dataSource = FakeSubagentSettingsDataSource(
                SubagentSettings(
                    enabled = false,
                    modelId = "  secondary  ",
                    reasoningEffort = "HIGH",
                    maxConcurrent = 99,
                    maxSteps = 1,
                ),
            )
            val state = newSubagentSettingsState(scope, dataSource)
            val loaded = state.awaitLoaded()
            assertTrue(loaded.isSuccess)
            assertEquals(
                SubagentSettings(enabled = false, modelId = "secondary", reasoningEffort = "high", maxConcurrent = 8, maxSteps = 8),
                state.settings.value,
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `首次读取失败保留默认设置且可重试成功`() = runBlocking {
        val scope = newScope()
        try {
            val dataSource = FakeSubagentSettingsDataSource(SubagentSettings(enabled = false, maxSteps = 32))
            dataSource.failReads = true
            val state = newSubagentSettingsState(scope, dataSource)
            val loaded = state.awaitLoaded()
            assertTrue(loaded.isFailure)
            assertEquals(SubagentSettings(), state.settings.value)
            dataSource.failReads = false
            val retried = state.reload()
            assertTrue(retried.isSuccess)
            assertEquals(SubagentSettings(enabled = false, maxSteps = 32), state.settings.value)
            // 重试再次失败时保留当前已生效的设置。
            dataSource.failReads = true
            assertTrue(state.reload().isFailure)
            assertEquals(SubagentSettings(enabled = false, maxSteps = 32), state.settings.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `更新先刷新内存并按收敛后的值持久化`() = runBlocking {
        val scope = newScope()
        try {
            val dataSource = FakeSubagentSettingsDataSource()
            val state = newSubagentSettingsState(scope, dataSource)
            assertTrue(state.awaitLoaded().isSuccess)
            state.update { current -> current.copy(modelId = "  fast  ", reasoningEffort = "bogus", maxSteps = 1) }
            assertEquals("fast", state.settings.value.modelId)
            assertEquals(null, state.settings.value.reasoningEffort)
            assertEquals(8, state.settings.value.maxSteps)
            val stored = assertNotNull(dataSource.stored)
            assertEquals(state.settings.value, stored)
            state.update { current -> current.copy(enabled = false, maxConcurrent = 6) }
            assertFalse(state.settings.value.enabled)
            assertEquals(false, dataSource.stored?.enabled)
            assertEquals(6, dataSource.stored?.maxConcurrent)
        } finally {
            scope.cancel()
        }
    }
}
