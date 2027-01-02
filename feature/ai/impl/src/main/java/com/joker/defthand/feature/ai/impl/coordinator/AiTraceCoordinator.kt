package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.runtime.convert.AiToolTraceConverter
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceOffer
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceSelection
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 绑定原始消息的转存草稿。
 * @param task 原始任务名称
 * @param macro 是否保存录制
 * @param rows 可供选择的步骤
 */
internal data class TraceDraft(val task: String, val macro: Boolean, val rows: List<TraceSelection>) {
    /**
     * @param values 表单选择
     * @return 步骤序号对应的错误提示
     */
    fun validate(values: List<TraceSelection>): Map<Int, String> = buildMap {
        if (values.none { it.selected && it.available }) put(0, "请至少选择一步")
        values.forEachIndexed { index, row ->
            if (row.selected && row.text == "") put(index, "请输入内容或取消选择")
        }
    }
}

/**
 * 聊天轨迹的可用性判定、草稿生成与持久化。
 * @param subscriptions 本地规则仓库
 */
internal class AiTraceCoordinator @Inject constructor(private val subscriptions: SubscriptionRepository) {
    /**
     * @param entry 助手回复
     * @return 当前回复可用的转存操作
     */
    suspend fun offer(entry: AiChatEntry.Assistant): TraceOffer? = withContext(Dispatchers.Default) {
        if (entry.status.phase == AiAssistantPhase.COMPLETED && !entry.body.failed) TraceOffer.from(entry.tools) else null
    }

    /**
     * @param entries 当前会话
     * @param key 助手消息标识
     * @param action 用户选择的目标格式
     * @return 具有可用操作的草稿
     */
    suspend fun prepare(entries: List<AiChatEntry>, key: String, action: AiReplySuggestionAction): TraceDraft? =
        withContext(Dispatchers.Default) {
            val index = entries.indexOfFirst { it.key == key }
            val assistant = entries.getOrNull(index) as? AiChatEntry.Assistant ?: return@withContext null
            if (assistant.status.phase != AiAssistantPhase.COMPLETED || assistant.body.failed) return@withContext null
            val macro = when (action) {
                AiReplySuggestionAction.CONVERT_TO_MACRO -> true
                AiReplySuggestionAction.CONVERT_TO_RULE -> false
            }
            val task = entries.take(index).filterIsInstance<AiChatEntry.User>().lastOrNull()?.text.orEmpty()
            val rows = TraceSelection.prepare(assistant.tools, macro)
            TraceDraft(task, macro, rows).takeIf { rows.any { it.available } }
        }

    /**
     * @param draft 来源草稿
     * @param selected 用户确认的步骤
     * @return 原生格式保存结果提示
     */
    suspend fun save(draft: TraceDraft, selected: List<TraceSelection>): String = withContext(Dispatchers.IO) {
        draft.validate(selected).values.firstOrNull()?.let { return@withContext it }
        val tools = selected.flatMap { it.materialize() }
        if (draft.macro) {
            val result = AiToolTraceConverter.toMacro(draft.task, tools)
            val macro = result.value ?: return@withContext result.skipped.first()
            val name = uniqueName(macro.name, RecordMacroState.macros.map { it.name })
            if (RecordMacroState.saveDraft(macro.copy(name = name))) "已保存录制「$name」，请从操作起始页回放"
            else "录制保存失败，请刷新后重试"
        } else {
            val result = AiToolTraceConverter.toRule(draft.task, tools)
            val rule = result.value ?: return@withContext result.skipped.first()
            val name = uniqueName(rule.name, subscriptions.getSubsEntries().mapNotNull { it.subscription?.name })
            when (subscriptions.addLocalSubscription(rule.copy(name = name))) {
                is SubscriptionImportResult.Success -> "已保存本地规则「$name」，请核对后启用"
                is SubscriptionImportResult.Failure -> "规则保存失败，请刷新后重试"
            }
        }
    }

    /**
     * @param base 任务生成的名称
     * @param names 同类对象名称
     * @return 可由管理工具唯一识别的名称，最终冲突由写锁内复核
     */
    private fun uniqueName(base: String, names: List<String>): String {
        val used = names.map { it.trim() }.toSet()
        val title = base.trim().ifBlank { "AI 操作" }
        var candidate = title
        var number = 2
        while (candidate in used) candidate = "$title (${number++})"
        return candidate
    }
}
