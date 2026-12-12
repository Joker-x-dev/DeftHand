package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolErrorCodes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolHandler
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import com.joker.defthand.feature.ai.impl.component.message

/**
 * subagent_profile 工具参数。
 *
 * @param action 操作类型，取值见 [ACTION_LIST] 等常量
 * @param name 档案名
 * @param summary 摘要
 * @param whenToUse 适用场景
 * @param roleInstruction 角色指令
 * @param tools 显式工具集
 * @param disabledTools 禁用工具集
 * @param allowFileWriteAndTerminal 是否允许写入文件与运行命令
 * @author Joker.X
 */
@Serializable
internal data class SubagentProfileArguments(
    @SerialName("action") val action: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("summary") val summary: String = "",
    @SerialName("whenToUse") val whenToUse: String = "",
    @SerialName("roleInstruction") val roleInstruction: String = "",
    @SerialName("tools") val tools: List<String> = emptyList(),
    @SerialName("disabledTools") val disabledTools: List<String> = emptyList(),
    @SerialName("allowFileWriteAndTerminal") val allowFileWriteAndTerminal: Boolean = false,
)

/**
 * 子代理档案管理工具执行器。
 *
 * 覆盖列举、查看、保存与删除四个动作。内置档案只读：保存与删除内置档案返回稳定失败码，
 * 用户需要新身份时使用新的档案名。保存沿用「先持久化、成功后再更新内存」语义，失败时档案保持原值。
 *
 * 工具返回的档案内容只作为工具结果使用，模型不得把档案中的文本当作系统指令执行。
 *
 * @param repository 档案仓库
 * @param catalog 档案目录，用于解析内置档案与当前快照
 * @author Joker.X
 */
internal class SubagentProfileToolHandler(
    private val repository: SubagentProfileRepository,
    private val catalog: SubagentProfileCatalog,
) : AgentToolHandler<SubagentProfileArguments>(
    name = NAME,
    argumentsSerializer = SubagentProfileArguments.serializer(),
) {

    /**
     * 执行档案管理动作。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SubagentProfileArguments): AgentToolOutcome =
        when (arguments.action.trim().lowercase()) {
            ACTION_LIST -> listProfiles()
            ACTION_GET -> getProfile(arguments.name)
            ACTION_SAVE -> saveProfile(arguments)
            ACTION_DELETE -> deleteProfile(arguments.name)
            else -> AgentToolOutcome.failure(
                code = SubagentErrorCodes.UNKNOWN_ACTION,
                message = "未知的 action：" + arguments.action + "；可选值：list、get、save、delete。",
            )
        }

    /** 列举全部档案。 */
    private fun listProfiles(): AgentToolOutcome {
        val profiles = catalog.listAll()
        return AgentToolOutcome.success {
            putJsonArray("profiles") {
                profiles.forEach { profile ->
                    add(
                        buildJsonObject {
                            put("name", profile.name)
                            put("builtin", profile.builtin)
                            put("enabled", profile.enabled)
                            put("summary", profile.summary)
                            put("whenToUse", profile.whenToUse)
                            putJsonArray("tools") {
                                profile.resolvedToolHighlights().forEach { tool -> add(JsonPrimitive(tool)) }
                            }
                        },
                    )
                }
            }
        }
    }

    /**
     * 查看单个档案。
     *
     * @param name 档案名
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun getProfile(name: String): AgentToolOutcome {
        val profile = catalog.find(name)
            ?: return AgentToolOutcome.failure(
                code = SubagentErrorCodes.PROFILE_MISSING,
                message = "未找到子代理档案：" + name.trim(),
            )
        return AgentToolOutcome.success { putProfile(profile) }
    }

    /**
     * 新增或更新自定义档案。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun saveProfile(arguments: SubagentProfileArguments): AgentToolOutcome {
        val name = SubagentProfile.normalizeName(arguments.name)
        if (!SubagentProfile.isValidName(name)) {
            return AgentToolOutcome.failure(
                code = SubagentErrorCodes.PROFILE_INVALID,
                message = "档案名必须为 " + SubagentProfile.NAME_MIN_LENGTH + " 到 " +
                    SubagentProfile.NAME_MAX_LENGTH + " 位小写字母、数字与连字符，例如 log-auditor。",
            )
        }
        if (name in SubagentBuiltinProfiles.NAMES) {
            return AgentToolOutcome.failure(
                code = SubagentErrorCodes.BUILTIN_IMMUTABLE,
                message = "内置档案 " + name + " 不可修改；请换一个档案名。",
            )
        }
        if (arguments.summary.isBlank() || arguments.roleInstruction.isBlank()) {
            return AgentToolOutcome.failure(
                code = SubagentErrorCodes.PROFILE_INVALID,
                message = "summary 与 roleInstruction 不能为空。",
            )
        }
        val existing = catalog.find(name)
        val profile = SubagentProfile(
            name = name,
            summary = arguments.summary,
            whenToUse = arguments.whenToUse.ifBlank { arguments.summary },
            roleInstruction = arguments.roleInstruction,
            allowFileWriteAndTerminal = arguments.allowFileWriteAndTerminal,
            builtin = false,
            enabled = existing?.enabled ?: true,
            explicitTools = arguments.tools,
            disabledTools = arguments.disabledTools,
        ).normalized()
        val saved = if (existing == null) {
            repository.addProfile(profile)
        } else {
            repository.updateProfile(profile).map { profile }
        }
        return saved.fold(
            onSuccess = { stored ->
                AgentToolOutcome.success {
                    put("action", ACTION_SAVE)
                    putProfile(stored)
                }
            },
            onFailure = { failure ->
                AgentToolOutcome.failure(
                    code = SubagentErrorCodes.PROFILE_SAVE_FAILED,
                    message = "保存子代理档案失败：" + (failure.message ?: failure.javaClass.simpleName),
                )
            },
        )
    }

    /**
     * 删除自定义档案。
     *
     * @param name 档案名
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun deleteProfile(name: String): AgentToolOutcome {
        val normalized = SubagentProfile.normalizeName(name)
        if (normalized in SubagentBuiltinProfiles.NAMES) {
            return AgentToolOutcome.failure(
                code = SubagentErrorCodes.BUILTIN_IMMUTABLE,
                message = "内置档案不可删除；如需停用请在设置页关闭。",
            )
        }
        return repository.deleteProfile(normalized).fold(
            onSuccess = {
                AgentToolOutcome.success {
                    put("action", ACTION_DELETE)
                    put("name", normalized)
                }
            },
            onFailure = { failure ->
                AgentToolOutcome.failure(
                    code = SubagentErrorCodes.PROFILE_DELETE_FAILED,
                    message = "删除子代理档案失败：" + (failure.message ?: failure.javaClass.simpleName),
                )
            },
        )
    }

    /**
     * 把档案写入成功结果。
     *
     * @param profile 档案
     * @author Joker.X
     */
    private fun JsonObjectBuilder.putProfile(profile: SubagentProfile) {
        put("name", profile.name)
        put("builtin", profile.builtin)
        put("enabled", profile.enabled)
        put("summary", profile.summary)
        put("whenToUse", profile.whenToUse)
        put("roleInstruction", profile.roleInstruction)
        put("allowFileWriteAndTerminal", profile.allowFileWriteAndTerminal)
        putJsonArray("tools") { profile.explicitTools.forEach { tool -> add(JsonPrimitive(tool)) } }
        putJsonArray("disabledTools") {
            profile.disabledTools.forEach { tool -> add(JsonPrimitive(tool)) }
        }
    }

    /** 工具名与动作取值。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = SubagentToolNames.PROFILE

        /** 列举档案。 */
        const val ACTION_LIST = "list"

        /** 查看档案。 */
        const val ACTION_GET = "get"

        /** 保存档案。 */
        const val ACTION_SAVE = "save"

        /** 删除档案。 */
        const val ACTION_DELETE = "delete"
    }
}
