package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 子代理档案目录。
 *
 * 在档案仓库之上提供按名称解析、派发候选过滤与面向模型的档案清单渲染：执行器与工具只依赖目录，
 * 不感知持久化格式，也不自行合并内置档案。
 *
 * 目录是只读视图，始终读取仓库当前快照：档案在设置页启停后，下一次派发立即生效。
 *
 * @param repository 档案仓库
 * @author Joker.X
 */
@Singleton
internal class SubagentProfileCatalog @Inject constructor(
    private val repository: SubagentProfileRepository,
) {

    /**
     * 全部档案，内置档案在前。
     *
     * @return 档案列表
     * @author Joker.X
     */
    fun listAll(): List<SubagentProfile> = repository.profiles.value

    /**
     * 可派发的档案，即已启用的档案。
     *
     * @return 已启用档案列表
     * @author Joker.X
     */
    fun activeProfiles(): List<SubagentProfile> = listAll().filter { profile -> profile.enabled }

    /**
     * 按名称查找已启用的档案。
     *
     * 名称为空时返回默认档案；名称非法、不存在或已停用时返回 null，由调用方给出可处置的失败原因。
     *
     * @param name 档案名
     * @return 档案，未命中时为 null
     * @author Joker.X
     */
    fun resolve(name: String): SubagentProfile? {
        val normalized = SubagentProfile.normalizeName(name)
        if (normalized.isEmpty()) {
            return activeProfiles().firstOrNull { profile ->
                profile.name == SubagentBuiltinProfiles.DEFAULT_NAME
            }
        }
        return activeProfiles().firstOrNull { profile -> profile.name == normalized }
    }

    /**
     * 按名称查找任意档案，包含已停用条目。
     *
     * @param name 档案名
     * @return 档案，未命中时为 null
     * @author Joker.X
     */
    fun find(name: String): SubagentProfile? {
        val normalized = SubagentProfile.normalizeName(name)
        if (normalized.isEmpty()) return null
        return listAll().firstOrNull { profile -> profile.name == normalized }
    }

    /**
     * 渲染面向模型的档案清单。
     *
     * 只列出已启用档案，并附带摘要与工具要点，使主 Agent 不必先调用档案管理工具就能判断派发对象；
     * 没有可用档案时给出显式提示，避免模型反复尝试。
     *
     * @return 档案清单文本
     * @author Joker.X
     */
    fun describeForModel(): String {
        val profiles = activeProfiles()
        if (profiles.isEmpty()) return "当前没有启用的子代理档案，先调用 " + SubagentToolNames.PROFILE + " 启用或新增档案。"
        return profiles.joinToString(separator = "\n") { profile ->
            val tag = if (profile.builtin) "" else " [自定义]"
            val tools = profile.resolvedToolHighlights().joinToString(", ")
            "- " + profile.name + tag + "：" + profile.whenToUse +
                if (tools.isEmpty()) "" else "（工具：" + tools + "）"
        }
    }
}
