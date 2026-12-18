package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile

/**
 * 子代理工具筛选策略。
 *
 * 把档案声明的工具集合、默认只读集合与两类硬约束合成为子代理可见的工具名集合：
 * 子代理自身工具（递归禁止）与独占前台交互的工具（并发互斥）任何档案都不能开放；
 * 写入与终端工具必须由档案显式开启，未开启时按默认只读集合裁剪。
 *
 * 策略是纯函数，不读取设备能力与持久化状态：能力裁剪由工具目录完成，档案裁剪由本类完成，
 * 两者叠加后的结果同时用于发布目录与复核调用。
 *
 * @author Joker.X
 */
internal object SubagentToolPolicy {

    /**
     * 判断工具是否允许子代理调用。
     *
     * @param profile 子代理档案
     * @param toolName 工具名
     * @return 允许调用时为 true
     * @author Joker.X
     */
    fun isAllowed(profile: SubagentProfile, toolName: String): Boolean {
        if (toolName.isBlank()) return false
        // 子代理工具对子代理永久关闭，嵌套深度因此固定为 1 层。
        if (toolName in SubagentToolNames.ALL) return false
        // 独占前台交互的工具在并发子代理之间会互相干扰，任何档案都不能开放。
        if (toolName in SubagentToolNames.GUI_FORBIDDEN) return false
        // 生图依赖主对话的本轮用户附件与会话历史，不向并发子代理开放。
        if (toolName in SubagentToolNames.MAIN_RUN_ONLY) return false
        if (toolName in profile.disabledTools) return false
        if (!profile.allowsAllTools) {
            // 显式工具集是封闭白名单：未列出的工具一律不发布。
            if (toolName !in profile.explicitTools) return false
            return toolName in SubagentToolNames.READ_ONLY || profile.allowFileWriteAndTerminal
        }
        if (toolName in SubagentToolNames.READ_ONLY) return true
        // 写入与终端能力默认关闭，必须由档案显式开启。
        return profile.allowFileWriteAndTerminal
    }

    /**
     * 按档案裁剪已发布的工具名集合。
     *
     * @param profile 子代理档案
     * @param publishedNames 主运行目录中已启用的工具名
     * @return 保持发布顺序的允许工具名集合
     * @author Joker.X
     */
    fun allowedTools(
        profile: SubagentProfile,
        publishedNames: Collection<String>,
    ): Set<String> = publishedNames
        .filterTo(linkedSetOf()) { toolName -> isAllowed(profile, toolName) }

    /**
     * 计算子代理目录需要禁用的工具名集合。
     *
     * @param publishedNames 主运行目录中已启用的工具名
     * @param allowedNames 按档案允许的工具名
     * @return 需要写入目录禁用集合的工具名，包含全部子代理工具
     * @author Joker.X
     */
    fun disabledTools(
        publishedNames: Collection<String>,
        allowedNames: Collection<String>,
    ): Set<String> {
        val disabled = linkedSetOf<String>()
        disabled += publishedNames
        disabled -= allowedNames.toSet()
        // 即使调用方传入的发布列表不含子代理工具，也显式关闭，避免依赖上游目录形状。
        disabled += SubagentToolNames.ALL
        return disabled
    }
}