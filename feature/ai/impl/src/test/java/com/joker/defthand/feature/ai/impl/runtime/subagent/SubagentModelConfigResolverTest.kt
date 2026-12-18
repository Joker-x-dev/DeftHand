package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体模型解析测试。
 *
 * 覆盖继承上下文固定父模型、干净上下文独立模型路由、思考强度按模型能力收敛、
 * 主运行目录开关收窄与模型不可用回落。
 */
class SubagentModelConfigResolverTest {

    private val capabilities = ModelReasoningCapabilities(
        supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
        canDisable = true,
    )

    private val primary = ModelConfig(
        providerId = "primary",
        providerName = "主供应商",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        baseUrl = "https://primary.example",
        apiKey = "p",
        model = "primary-model",
        modelDisplayName = "Primary",
        contextWindow = 128_000,
        systemPrompt = "primary system prompt",
        terminalTools = false,
        browserTools = true,
        deviceDirectTools = true,
        deviceSensitiveReadTools = false,
        deviceSensitiveActionTools = false,
        thinkingEnabled = true,
        reasoningEffort = ReasoningEffort.MEDIUM,
        reasoningCapabilities = capabilities,
        autoCompactionEnabled = true,
        subagentTools = true,
    )

    private val fastBase = primary.copy(
        providerId = "fast",
        providerName = "快速供应商",
        baseUrl = "https://fast.example",
        apiKey = "f",
        model = "fast-model",
        modelDisplayName = "Fast",
        contextWindow = 64_000,
        systemPrompt = "fast system prompt",
        terminalTools = true,
        browserTools = false,
        deviceDirectTools = false,
        deviceSensitiveReadTools = true,
        deviceSensitiveActionTools = true,
        thinkingEnabled = false,
        reasoningEffort = null,
        autoCompactionEnabled = false,
        subagentTools = false,
    )

    private val secondary: (String) -> ModelConfig? = { id -> if (id == "fast") fastBase else null }

    @Test
    fun `fork 始终沿用父模型与父思考强度且不解析独立模型`() {
        val settings = SubagentSettings(modelId = "fast", reasoningEffort = ReasoningEffort.LOW.wireValue)
        var requested = 0
        val resolved = SubagentModelConfigResolver.resolve(primary, settings, forked = true) { id ->
            requested += 1
            secondary(id)
        }
        assertSame(primary, resolved)
        assertEquals(0, requested)
        assertEquals("primary-model", resolved.model)
        assertEquals(ReasoningEffort.MEDIUM, resolved.reasoningEffort)
    }

    @Test
    fun `干净上下文路由到独立模型并继承目录权限开关`() {
        val settings = SubagentSettings(modelId = "fast", reasoningEffort = ReasoningEffort.HIGH.wireValue)
        val resolved = SubagentModelConfigResolver.resolve(primary, settings, forked = false, secondaryBaseProvider = secondary)
        assertEquals("fast-model", resolved.model)
        assertEquals("https://fast.example", resolved.baseUrl)
        assertEquals("fast system prompt", resolved.systemPrompt)
        assertEquals(ReasoningEffort.HIGH, resolved.reasoningEffort)
        assertTrue(resolved.thinkingEnabled)
        // 目录开关与能力收窄到父运行，独立模型不能放宽权限。
        assertEquals(primary.terminalTools, resolved.terminalTools)
        assertEquals(primary.browserTools, resolved.browserTools)
        assertEquals(primary.deviceDirectTools, resolved.deviceDirectTools)
        assertEquals(primary.deviceSensitiveReadTools, resolved.deviceSensitiveReadTools)
        assertEquals(primary.deviceSensitiveActionTools, resolved.deviceSensitiveActionTools)
        assertEquals(primary.subagentTools, resolved.subagentTools)
        assertEquals(primary.autoCompactionEnabled, resolved.autoCompactionEnabled)
    }

    @Test
    fun `独立模型思考强度按能力收敛且关闭思考受支持时生效`() {
        val high = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = "fast", reasoningEffort = ReasoningEffort.MAX.wireValue),
            forked = false,
            secondaryBaseProvider = secondary,
        )
        assertEquals(ReasoningEffort.HIGH, high.reasoningEffort)

        val noCapabilities = fastBase.copy(reasoningCapabilities = null, reasoningEffort = ReasoningEffort.LOW)
        val withoutDeclaration = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = "narrow", reasoningEffort = ReasoningEffort.OFF.wireValue),
            forked = false,
            secondaryBaseProvider = { noCapabilities },
        )
        assertEquals(ReasoningEffort.OFF, withoutDeclaration.reasoningEffort)
        assertEquals(false, withoutDeclaration.thinkingEnabled)

        val unsupported = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = "narrow", reasoningEffort = ReasoningEffort.HIGH.wireValue),
            forked = false,
            secondaryBaseProvider = { noCapabilities },
        )
        assertEquals(ReasoningEffort.LOW, unsupported.reasoningEffort)
    }

    @Test
    fun `跟随主模型时保留父系统提示并应用设置中的思考强度`() {
        val resolved = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = null, reasoningEffort = ReasoningEffort.LOW.wireValue),
            forked = false,
            secondaryBaseProvider = secondary,
        )
        assertEquals("primary-model", resolved.model)
        assertEquals(primary.systemPrompt, resolved.systemPrompt)
        assertEquals(ReasoningEffort.LOW, resolved.reasoningEffort)
        assertEquals(true, resolved.thinkingEnabled)
    }

    @Test
    fun `独立模型不可用时回落主模型`() {
        val resolved = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = "deleted-model"),
            forked = false,
            secondaryBaseProvider = secondary,
        )
        assertEquals("primary-model", resolved.model)
        assertEquals(primary.systemPrompt, resolved.systemPrompt)
        assertEquals(primary.effectiveReasoningEffort, resolved.reasoningEffort)
    }

    @Test
    fun `空白模型标识视为跟随主模型`() {
        val resolved = SubagentModelConfigResolver.resolve(
            primary,
            SubagentSettings(modelId = "   "),
            forked = false,
            secondaryBaseProvider = { error("空白标识不应解析独立模型") },
        )
        assertEquals("primary-model", resolved.model)
    }

    @Test
    fun `设置默认值与范围符合约束`() {
        val defaults = SubagentSettings()
        assertTrue(defaults.enabled)
        assertNull(defaults.modelId)
        assertNull(defaults.reasoningEffort)
        assertEquals(4, defaults.maxConcurrent)
        assertEquals(24, defaults.maxSteps)
        assertEquals(1, defaults.copy(maxConcurrent = -3).effectiveMaxConcurrent)
        assertEquals(8, defaults.copy(maxConcurrent = 99).effectiveMaxConcurrent)
        assertEquals(8, defaults.copy(maxSteps = 1).effectiveMaxSteps)
        assertEquals(64, defaults.copy(maxSteps = 999).effectiveMaxSteps)
        assertEquals(listOf(2, 3, 4, 6, 8), SubagentSettings.CONCURRENT_CHOICES)
        assertEquals(listOf(16, 24, 32, 48), SubagentSettings.MAX_STEPS_CHOICES)
        assertNull(defaults.copy(modelId = "  ", reasoningEffort = "bogus").normalized().modelId)
        assertEquals(
            SubagentSettings(maxConcurrent = 8, maxSteps = 8, modelId = "fast", reasoningEffort = "high"),
            defaults.copy(modelId = " fast ", reasoningEffort = "high", maxConcurrent = 99, maxSteps = 1).normalized(),
        )
    }
}
