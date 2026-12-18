package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 模型编辑草稿测试：覆盖思考能力继承、显式覆写激活与保存折算规则。
 */
class ProviderModelEditDraftTest {

    /** 模型元数据开启思考但覆写关闭时，草稿展示关闭并保留覆写值。 */
    @Test
    fun `fromModel 使用有效思考开关`() {
        val model = ProviderModel(modelId = "m", reasoning = true, reasoningOverride = false)
        val draft = ProviderModelDraft.fromModel(model)
        assertFalse(draft.supportsReasoning)
        assertEquals(false, draft.reasoningOverride)
    }

    /** 默认思考强度被纳入支持列表，避免界面选中却不在能力集合中。 */
    @Test
    fun `fromModel 补齐默认思考强度`() {
        val model = ProviderModel(
            modelId = "m",
            reasoning = true,
            reasoningCapabilities = ModelReasoningCapabilities(
                supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                defaultEffort = ReasoningEffort.MEDIUM,
            ),
        )
        val draft = ProviderModelDraft.fromModel(model).withDefaultReasoningEffort()
        assertTrue(ReasoningEffort.MEDIUM in draft.reasoningEfforts)
        assertTrue(draft.supportsReasoning)
        assertEquals(null, draft.reasoningOverride)
    }

    /** 显式开关同步思考覆写，继承选项恢复模型元数据的思考开关。 */
    @Test
    fun `思考开关与覆写保持同步`() {
        val draft = ProviderModelDraft(modelId = "m")
        assertTrue(draft.withSupportsReasoning(true).let { it.supportsReasoning && it.reasoningOverride == true })
        assertTrue(draft.withSupportsReasoning(false).let { !it.supportsReasoning && it.reasoningOverride == false })
        assertTrue(draft.withReasoningOverride(null, inheritedReasoning = true).let { it.supportsReasoning && it.reasoningOverride == null })
        assertTrue(draft.withReasoningOverride(false, inheritedReasoning = true).let { !it.supportsReasoning && it.reasoningOverride == false })
    }

    /** 编辑能力约束会激活显式覆写，关闭思考的草稿保持关闭。 */
    @Test
    fun `编辑思考能力激活显式覆写`() {
        val enabled = ProviderModelDraft(modelId = "m", supportsReasoning = true)
        val active = enabled.copy(reasoningEfforts = setOf(ReasoningEffort.HIGH)).activateReasoningOverride()
        assertEquals(true, active.reasoningOverride)
        val disabled = ProviderModelDraft(modelId = "m", supportsReasoning = false)
        assertNull(disabled.copy(reasoningEfforts = setOf(ReasoningEffort.HIGH)).activateReasoningOverride().reasoningOverride)
    }

    /** 能力折算收敛力度集合、默认强度与预算字段。 */
    @Test
    fun `思考能力折算`() {
        assertNull(ProviderModelDraft(modelId = "m").toCapabilitiesOverride(100))
        val draft = ProviderModelDraft(
            modelId = "m",
            supportsReasoning = true,
            reasoningEfforts = setOf(ReasoningEffort.HIGH, ReasoningEffort.LOW, ReasoningEffort.DEFAULT, ReasoningEffort.OFF),
            reasoningDefault = ReasoningEffort.MEDIUM,
            reasoningMandatory = true,
            reasoningCanDisable = true,
            reasoningSupportsBudget = true,
            maxBudgetTokens = "1024",
        )
        val capabilities = draft.toCapabilitiesOverride(1024)!!
        assertEquals(listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH), capabilities.supportedEfforts)
        assertEquals(ReasoningEffort.DEFAULT, capabilities.defaultEffort)
        assertTrue(capabilities.mandatory)
        assertFalse(capabilities.canDisable)
        assertTrue(capabilities.supportsBudget)
        assertEquals(1024, capabilities.maxBudgetTokens)
    }

    /** 继承状态下能力未变保留继承；能力变化时保存为显式开启，显式开关原样保留。 */
    @Test
    fun `保存时解析有效思考覆写`() {
        val base = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            defaultEffort = ReasoningEffort.HIGH,
            mandatory = true,
            canDisable = false,
        )
        val inherited = ProviderModelDraft(modelId = "m", supportsReasoning = true, reasoningOverride = null, reasoningEfforts = setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH), reasoningDefault = ReasoningEffort.HIGH, reasoningMandatory = true)
        assertNull(inherited.resolveReasoningOverride(base, null))
        val changed = inherited.copy(reasoningEfforts = setOf(ReasoningEffort.LOW))
        assertEquals(true, changed.resolveReasoningOverride(base, null))
        assertEquals(false, inherited.copy(reasoningOverride = false, supportsReasoning = false).resolveReasoningOverride(base, null))
        assertEquals(true, inherited.copy(reasoningOverride = true).resolveReasoningOverride(null, null))
    }
}
