
package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * manage_automation 工具参数。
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
)

/**
 * 录制管理工具。
 *
 * @author Joker.X
 */
internal class ManageAutomationToolHandler(
    private val subscriptionRepository: SubscriptionRepository,
) : AgentToolHandler<ManageAutomationArguments>(
    name = NAME,
    argumentsSerializer = ManageAutomationArguments.serializer(),
) {

    override suspend fun invoke(arguments: ManageAutomationArguments): AgentToolOutcome {
        val macro = RecordMacroState.macros.firstOrNull { it.name == arguments.name }
        return when (arguments.op) {
            "macro.list" -> AgentToolOutcome.success {
                put("count", RecordMacroState.macros.size)
                put("names", RecordMacroState.macros.joinToString(", ") { it.name })
            }

            "macro.steps" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                AgentToolOutcome.success {
                    put("count", macro.steps.size)
                    put("steps", macro.steps.mapIndexed { index, step -> (index + 1).toString() + "." + step.type.name }.joinToString(", "))
                }
            }

            "macro.keepSteps" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                val kept = macro.steps.filterIndexed { index, _ -> (index + 1) in arguments.keep }
                RecordMacroState.setMacroSteps(macro.id, kept)
                AgentToolOutcome.success { put("kept", kept.size) }
            }

            "macro.rename" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                RecordMacroState.renameMacro(macro.id, arguments.newName)
                AgentToolOutcome.success { put("name", arguments.newName) }
            }

            "macro.setEnabled" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                RecordMacroState.setMacroEnabled(macro.id, arguments.enabled ?: false)
                AgentToolOutcome.success { put("enabled", arguments.enabled ?: false) }
            }

            "macro.delete" -> {
                if (macro == null) return AgentToolOutcome.failure("NOT_FOUND", "未找到录制")
                RecordMacroState.deleteMacro(macro.id)
                AgentToolOutcome.success { put("deleted", true) }
            }

            "rule.list" -> {
                val repository = subscriptionRepository
                val entries = repository.getSubsEntries()
                AgentToolOutcome.success {
                    put("count", entries.size)
                    put("names", entries.joinToString(", ") { it.subscription?.name.orEmpty() })
                }
            }

            "rule.setEnabled" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().firstOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                repository.updateEnable(entry.subsItem.id, arguments.enabled ?: false)
                AgentToolOutcome.success { put("enabled", arguments.enabled ?: false) }
            }

            "rule.steps" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().firstOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                val groups = entry.subscription?.apps.orEmpty().flatMap { app -> app.groups }
                AgentToolOutcome.success {
                    put("count", groups.size)
                    put("groups", groups.joinToString(", ") { group -> group.name })
                }
            }

            "rule.keepRules" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().firstOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                repository.mutateSubscription(entry.subsItem.id) { current ->
                    current.copy(apps = current.apps.map { app ->
                        app.copy(groups = app.groups.map { group ->
                            if (group.name != arguments.group) group else group.copy(
                                rules = group.rules.filterIndexed { index, _ ->
                                    (index + 1) in arguments.keep
                                },
                            )
                        })
                    })
                }
                AgentToolOutcome.success { put("kept", arguments.keep.size) }
            }

            "rule.rename" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().firstOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                repository.mutateSubscription(entry.subsItem.id) { current ->
                    if (arguments.group.isBlank()) {
                        current.copy(name = arguments.newName)
                    } else {
                        current.copy(apps = current.apps.map { app ->
                            app.copy(groups = app.groups.map { group ->
                                if (group.name == arguments.group) group.copy(name = arguments.newName) else group
                            })
                        })
                    }
                }
                AgentToolOutcome.success { put("renamed", arguments.newName) }
            }

            "rule.delete" -> {
                val repository = subscriptionRepository
                val entry = repository.getSubsEntries().firstOrNull {
                    it.subscription?.name == arguments.subscription
                } ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到订阅")
                if (arguments.group.isBlank()) {
                    repository.delete(entry.subsItem.id)
                    AgentToolOutcome.success { put("deleted", "subscription") }
                } else {
                    repository.mutateSubscription(entry.subsItem.id) { current ->
                        current.copy(apps = current.apps.mapNotNull { app ->
                            val groups = app.groups.filterNot { group -> group.name == arguments.group }
                            if (groups.isEmpty()) null else app.copy(groups = groups)
                        })
                    }
                    AgentToolOutcome.success { put("deleted", "group") }
                }
            }

            else -> AgentToolOutcome.failure("UNSUPPORTED", "暂不支持该操作")
        }
    }

    companion object {
        /** 工具名。 */
        const val NAME = "manage_automation"
    }
}
