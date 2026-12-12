package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.AiLocalModelConfigDataSource
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 端侧模型默认推理属性测试。
 *
 * 锁定窗口默认值与上限：默认取导入时填写的最大生成 token，上限为模型声明的上下文；
 * 用户保存过覆盖值时一律以覆盖值为准。这些规则决定引擎实际加载的上下文长度。
 *
 * @author Joker.X
 */
class LocalModelConfigStoreRepositoryTest {

    /** 测试用协程作用域，Unconfined 保证数据源首帧立即生效。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /** 数据源替身。 */
    private val dataSource = FakeLocalModelConfigDataSource()

    /** 被测仓库。 */
    private val repository = LocalModelConfigStoreRepository(dataSource, scope)

    /** 默认窗口取导入的最大生成 token。 */
    @Test
    fun `默认窗口取导入的最大生成 token`() {
        val config = repository.effective(model(maxContextLength = 32_000, defaultMaxTokens = 4_000))
        assertEquals(4_000, config.maxNumTokens)
        assertEquals(ModelBackend.GPU, config.backend)
    }

    /** 未提供默认值时取模型上下文。 */
    @Test
    fun `未提供默认值时取模型上下文`() {
        val config = repository.effective(model(maxContextLength = 32_000, defaultMaxTokens = 0))
        assertEquals(32_000, config.maxNumTokens)
    }

    /** 默认值超过模型上下文时收敛到上限。 */
    @Test
    fun `默认值超过模型上下文时收敛到上限`() {
        val config = repository.effective(model(maxContextLength = 8_192, defaultMaxTokens = 64_000))
        assertEquals(8_192, config.maxNumTokens)
    }

    /** 未声明上下文时退回应用默认值。 */
    @Test
    fun `未声明上下文时退回应用默认值`() {
        val config = repository.effective(model(maxContextLength = 0, defaultMaxTokens = 0))
        assertEquals(LocalModelConfig.DEFAULT_MAX_TOKENS, config.maxNumTokens)
    }

    /** Agent 模型默认窗口不小于工具声明下限。 */
    @Test
    fun `Agent 模型默认窗口不小于工具下限`() {
        val config = repository.effective(model(supportAgent = true))
        assertEquals(LocalModelConfig.AGENT_MIN_CONTEXT_TOKENS, config.maxNumTokens)
    }

    /** Agent 模型保存的小窗口按工具下限生效。 */
    @Test
    fun `Agent 模型保存的小窗口按工具下限生效`() = runBlocking {
        repository.save("gemma", LocalModelConfig(maxNumTokens = 2_000))
        val config = repository.effective(model(supportAgent = true))
        assertEquals(LocalModelConfig.AGENT_MIN_CONTEXT_TOKENS, config.maxNumTokens)
    }

    /** Agent 模型的下限受模型真实上下文约束。 */
    @Test
    fun `Agent 模型下限收敛到模型上下文`() {
        val config = repository.effective(
            model(maxContextLength = 8_192, supportAgent = true),
        )
        assertEquals(8_192, config.maxNumTokens)
    }

    /** 未覆盖时思考默认值来自全局设置。 */
    @Test
    fun `思考默认值透传给未覆盖模型`() {
        assertTrue(repository.effective(model(), defaultThinkingEnabled = true).thinkingEnabled)
        assertFalse(repository.effective(model(), defaultThinkingEnabled = false).thinkingEnabled)
    }

    /** 推理参数覆盖优先，思考开关跟随全局值。 */
    @Test
    fun `推理参数覆盖优先但思考跟随全局`() = runBlocking {
        repository.save("gemma", LocalModelConfig(maxNumTokens = 2_000, thinkingEnabled = false))
        val config = repository.effective(model(), defaultThinkingEnabled = true)
        assertEquals(2_000, config.maxNumTokens)
        assertTrue(config.thinkingEnabled)
    }

    /** 历史保存的思考值不会覆盖全局关闭状态。 */
    @Test
    fun `历史思考值不覆盖全局关闭`() = runBlocking {
        repository.save("gemma", LocalModelConfig(maxNumTokens = 2_000, thinkingEnabled = true))
        val config = repository.effective(model(), defaultThinkingEnabled = false)
        assertFalse(config.thinkingEnabled)
    }

    /** 构造端侧模型。 */
    private fun model(
        maxContextLength: Int = 32_000,
        defaultMaxTokens: Int = 4_000,
        supportAgent: Boolean = false,
    ): LocalModel = LocalModel(
        id = "gemma",
        displayName = "Gemma 4",
        modelId = "litert-community/gemma-4",
        fileName = "gemma.litertlm",
        commitHash = "abc",
        sizeBytes = 1L,
        minRamGb = 8,
        supportVision = true,
        description = "test",
        maxContextLength = maxContextLength,
        defaultMaxTokens = defaultMaxTokens,
        supportAgent = supportAgent,
        accelerators = listOf("gpu", "cpu"),
    )
}

/**
 * 端侧模型个性化设置数据源替身。
 *
 * 用内存状态模拟数据库 Flow，保存后立刻向观察方推送最新映射。
 *
 * @author Joker.X
 */
private class FakeLocalModelConfigDataSource : AiLocalModelConfigDataSource {

    /** 内存中的个性化设置。 */
    private val state = MutableStateFlow<Map<String, LocalModelConfig>>(emptyMap())

    override suspend fun upsert(modelId: String, config: LocalModelConfig) {
        state.update { current -> current + (modelId to config) }
    }

    override suspend fun delete(modelId: String) {
        state.update { current -> current - modelId }
    }

    override fun observeAll(): Flow<Map<String, LocalModelConfig>> = state
}
