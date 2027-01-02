package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * 自动化管理参数。步骤序号从 1 开始。
 * @param op 操作标识
 * @param name 录制名称
 * @param newName 重命名目标
 * @param enabled 目标开关状态
 * @param keep 保留序号
 * @param subscription 订阅名称
 * @param group 规则组名称
 * @param packageName 快照所属应用
 * @param snapshotId 快照编号
 * @param target 节点关键词或唯一标识
 * @param step 操作序号
 * @param order 完整重排序列
 * @param gesture 手势类型
 * @param delayMs 操作前等待毫秒数
 * @param durationMs 手势持续毫秒数
 * @param text 输入步骤的新内容
 * @param deleteSubscription 明确删除整个订阅的标识
 *
 * @author Joker.X
 */
@Serializable
internal data class ManageAutomationArguments(
    val op: String,
    val name: String = "",
    @SerialName("new_name") val newName: String = "",
    val enabled: Boolean? = null,
    val keep: List<Int> = emptyList(),
    val subscription: String = "",
    val group: String = "",
    @SerialName("package_name") val packageName: String = "",
    @SerialName("snapshot_id") val snapshotId: String = "",
    val target: String = "",
    val step: Int = 0,
    val order: List<Int> = emptyList(),
    val gesture: String = "click",
    @SerialName("delay_ms") val delayMs: Long? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val text: String? = null,
    @SerialName("delete_subscription") val deleteSubscription: Boolean = false,
)

/**
 * 录制与规则管理工具。
 *
 * @author Joker.X
 */
internal class ManageAutomationToolHandler(
    private val subscriptionRepository: SubscriptionRepository,
    private val editor: () -> AutomationSnapshotEditor,
) : AgentToolHandler<ManageAutomationArguments>(
    name = NAME,
    argumentsSerializer = ManageAutomationArguments.serializer(),
) {

    /**
     * @param arguments 经过反序列化的管理参数
     * @return 查询或写入的实际结果
     */
    override suspend fun invoke(arguments: ManageAutomationArguments): AgentToolOutcome {
        if (arguments.op.endsWith(".setEnabled") && arguments.enabled == null) {
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "请指定启用状态")
        }
        if (arguments.op.endsWith(".rename") && arguments.newName.isBlank()) {
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "名称不能为空")
        }
        val macro = RecordMacroState.macros.singleOrNull { it.name == arguments.name }
        return when (arguments.op) {
            "macro.create", "macro.insert", "macro.reorder", "macro.timing", "rule.insert", "rule.reorder", "rule.timing",
            "snapshot.list", "snapshot.search", "rule.create", "rule.keepRules", "rule.retarget", "macro.retarget" -> editor().execute(arguments)
            "macro.input" -> {
                val steps = macro?.steps?.toMutableList() ?: return AgentToolOutcome.failure("NOT_FOUND", "请指定唯一录制")
                val step = steps.getOrNull(arguments.step - 1)
                if (step?.type != RecordStepType.INPUT || (arguments.text == null || arguments.text.length !in 1..4000)) {
                    return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "请指定输入步骤和新内容")
                }
                steps[arguments.step - 1] = step.copy(text = arguments.text)
                if (!RecordMacroState.saveDraft(macro.copy(steps = steps), macro)) {
                    return AgentToolOutcome.failure("SAVE_FAILED", "录制保存失败")
                }
                AgentToolOutcome.success { put("updated_step", arguments.step) }
            }
            "macro.list" -> AgentToolOutcome.success {
                put("count", RecordMacroState.macros.size)
                put("names", RecordMacroState.macros.joinToString(", ") { it.name })
            }

            "macro.steps" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                AgentToolOutcome.success {
                    put("enabled", macro.enabled)
                    put("count", macro.steps.size)
                    put("steps", macro.steps.mapIndexed { index, step ->
                        val label = when (step.type) {
                            RecordStepType.CLICK -> "点击"
                            RecordStepType.LONG_PRESS -> "长按"
                            RecordStepType.SWIPE -> "滑动"
                            RecordStepType.INPUT -> "输入文字"
                            RecordStepType.BACK -> "返回"
                        }
                        (index + 1).toString() + ". " + label + " 延迟" + step.delayMs + "ms 时长" + step.durationMs + "ms"
                    }.joinToString())
                }
            }

            "macro.keepSteps" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                val kept = macro.steps.filterIndexed { index, _ -> (index + 1) in arguments.keep }
                if (kept.isEmpty() || kept.size != arguments.keep.size ||
                    !RecordMacroState.saveDraft(macro.copy(steps = kept), macro)
                ) return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "请核对保留步骤，录制未保存")
                AgentToolOutcome.success { put("kept", kept.size) }
            }

            "macro.rename" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                if (RecordMacroState.macros.any { it.id != macro.id && it.name == arguments.newName }) {
                    return AgentToolOutcome.failure("INVALID_ARGUMENTS", "录制名称重复")
                }
                if (!RecordMacroState.saveDraft(macro.copy(name = arguments.newName), macro)) {
                    return AgentToolOutcome.failure("SAVE_FAILED", "录制已变化或保存失败，请重新读取")
                }
                AgentToolOutcome.success { put("name", arguments.newName) }
            }

            "macro.setEnabled" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                if (!RecordMacroState.saveDraft(macro.copy(enabled = arguments.enabled ?: false), macro)) {
                    return AgentToolOutcome.failure("SAVE_FAILED", "录制已变化或保存失败，请重新读取")
                }
                AgentToolOutcome.success { put("enabled", arguments.enabled ?: false) }
            }

            "macro.delete" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                if (!RecordMacroState.deleteVerified(macro)) {
                    return AgentToolOutcome.failure("SAVE_FAILED", "录制已变化或保存失败，请重新读取")
                }
                AgentToolOutcome.success { put("deleted", true) }
            }

            "rule.list" -> {
                val repository = subscriptionRepository
                val entries = repository.getSubsEntries().filter { entry ->
                    arguments.packageName.isBlank() || entry.subscription?.apps?.any { it.id == arguments.packageName } == true
                }
                AgentToolOutcome.success {
                    put("count", entries.size)
                    put("names", entries.joinToString(", ") { it.subscription?.name.orEmpty() })
                }
            }

            "rule.setEnabled" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().singleOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                repository.updateEnable(entry.subsItem.id, arguments.enabled ?: false)
                AgentToolOutcome.success { put("enabled", arguments.enabled ?: false) }
            }

            "rule.steps" -> {
                // 只读查询兼容录制名称字段，写操作仍要求明确的订阅名称。
                val subscription = arguments.subscription.ifBlank { arguments.name }
                val entry = subscriptionRepository.getSubsEntries().singleOrNull {
                    it.subscription?.name == subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "请核对订阅名称，或先查看规则列表")
                val groups = entry.subscription?.apps.orEmpty()
                    .filter { arguments.packageName.isBlank() || it.id == arguments.packageName }
                    .flatMap { app ->
                        app.groups.filter { arguments.group.isBlank() || it.name == arguments.group }
                            .map { app.id to it }
                    }
                AgentToolOutcome.success {
                    put("enabled", entry.subsItem.enable)
                    put("count", groups.size)
                    put("groups", groups.take(40).joinToString { (id, group) ->
                        id + " / " + group.name + " / " + group.rules.size + "步"
                    })
                    if (groups.size == 1) {
                        put("steps", groups.single().second.rules.mapIndexed { index, rule ->
                            val action = when (rule.action) {
                                null, "click", "clickNode", "clickCenter" -> "点击"
                                "longClick", "longClickNode", "longClickCenter" -> "长按"
                                "swipe" -> if (rule.swipeArg?.end == null) "定点按压" else "滑动"
                                "back" -> "返回"
                                else -> "其他操作"
                            }
                            val target = rule.name ?: rule.matches?.firstOrNull()?.take(100).orEmpty()
                            (index + 1).toString() + ". " + action + " " + target +
                                " 延迟" + (rule.actionDelay ?: groups.single().second.actionDelay ?: 0) + "ms" +
                                (rule.swipeArg?.let { " 时长" + it.duration + "ms" } ?: "")
                        }.joinToString())
                    }
                }
            }

            "rule.rename", "rule.delete" -> changeRule(arguments)
            else -> AgentToolOutcome.failure("UNSUPPORTED", "暂不支持该操作")
        }
    }

    /**
     * @param arguments 指定订阅、规则组和删除范围的管理参数
     * @return 版本校验与持久化结果
     */
    private suspend fun changeRule(arguments: ManageAutomationArguments): AgentToolOutcome {
        val entries = subscriptionRepository.getSubsEntries()
        val entry = entries.singleOrNull {
            it.subscription?.name == arguments.subscription
        } ?: return AgentToolOutcome.failure("NOT_FOUND", "订阅不存在或名称重复")
        val original = entry.subscription ?: return AgentToolOutcome.failure("NOT_FOUND", "订阅不可读")
        val delete = arguments.op == "rule.delete"
        if (delete && arguments.deleteSubscription != arguments.group.isBlank()) {
            return AgentToolOutcome.failure("INVALID_ARGUMENTS", "请指定规则组，删除整个订阅需要明确确认")
        }
        if (delete && arguments.deleteSubscription) {
            if (!subscriptionRepository.deleteVerified(original)) {
                return AgentToolOutcome.failure("SAVE_FAILED", "订阅已变化，请重新读取")
            }
            return AgentToolOutcome.success { put("deleted", "subscription") }
        }
        val name = arguments.newName.trim()
        val updated = if (arguments.group.isBlank()) {
            if (entries.any { it.subsItem.id != original.id && it.subscription?.name?.trim() == name }) {
                return AgentToolOutcome.failure("INVALID_ARGUMENTS", "订阅名称重复")
            }
            original.copy(name = name)
        } else {
            val target = original.apps.filter { arguments.packageName.isBlank() || it.id == arguments.packageName }
                .flatMap { it.groups }.singleOrNull { it.name == arguments.group }
                ?: return AgentToolOutcome.failure("NOT_FOUND", "规则组不存在或名称重复，请核对应用")
            val owner = original.apps.single { app -> app.groups.any { it === target } }
            if (!delete && owner.groups.any { it !== target && it.name.trim() == name }) {
                return AgentToolOutcome.failure("INVALID_ARGUMENTS", "规则组名称重复")
            }
            original.copy(apps = original.apps.mapNotNull { app ->
                if (app !== owner) return@mapNotNull app
                val groups = app.groups.mapNotNull { group ->
                    when {
                        group !== target -> group
                        delete -> null
                        else -> group.copy(name = name)
                    }
                }
                if (groups.isEmpty()) null else app.copy(groups = groups)
            })
        }
        val result = subscriptionRepository.replaceVerified(original, updated)
        if (result !is SubscriptionImportResult.Success || result.subscription != updated) {
            return AgentToolOutcome.failure("SAVE_FAILED", "订阅已变化或保存失败")
        }
        return AgentToolOutcome.success {
            if (delete) put("deleted", "group") else put("renamed", name)
        }
    }

    companion object {
        /** 工具名。 */
        const val NAME = "manage_automation"
    }
}
