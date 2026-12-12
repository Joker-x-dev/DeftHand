package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.impl.runtime.prompt.Prompts

/**
 * Agent 系统提示模板来源。
 *
 * 模板正文随 App 发布在 `assets/prompts/` 下，与项目既有提示词资源共用同一套读取与渲染方式；
 * 通过本契约注入后，调用方可以在不依赖 Android 资源的情况下替换模板，测试因此不需要应用上下文。
 *
 * @author Joker.X
 */
internal fun interface AgentPromptTemplate {

    /**
     * 读取系统提示模板原文。
     *
     * @return 含占位符的模板正文
     * @throws IllegalStateException 资源缺失、读取失败或内容为空时
     * @author Joker.X
     */
    fun agentSystem(): String

    companion object {

        /** Agent 系统提示在 `assets/prompts/` 下的文件名。 */
        const val AGENT_SYSTEM_RESOURCE = "agent-system.md"

        /**
         * 创建读取随 App 发布资源的模板来源。
         *
         * @return 基于 assets 提示词资源的模板来源
         * @author Joker.X
         */
        fun assets(): AgentPromptTemplate =
            AgentPromptTemplate { Prompts.read(AGENT_SYSTEM_RESOURCE) }
    }
}
