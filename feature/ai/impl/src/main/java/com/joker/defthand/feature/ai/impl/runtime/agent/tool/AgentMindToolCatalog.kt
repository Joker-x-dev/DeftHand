package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.model.BuiltinTool

/** 主对话的个人文档与探索笔记工具。 */
internal object AgentMindToolCatalog {
    /** 修改前必须读取目标文档版本。 */
    private val revision = AgentToolSchema.text("上次读取目标文档得到的 revision", maxLength = 64)

    /** 独立笔记的稳定标识。 */
    private val slug = AgentToolSchema.text("小写字母或数字开头，可含短横线和下划线", maxLength = 64)

    /** 可编辑文档范围。 */
    private val volume = AgentToolSchema.enumString("当前关注、互动偏好、长期记忆", "focus", "rapport", "memory")

    /**
     * 根据写入权限生成模型声明。
     * @param writable 是否允许修改个人文档
     * @return 当前可用的工具
     */
    fun descriptors(writable: Boolean): List<AgentToolDescriptor> = buildList {
        add(agentToolDescriptor(
            name = BuiltinTool.MIND_READ,
            description = "按需读取当前关注、互动偏好、长期记忆或探索笔记。briefs 不传 slug 列出笔记，all 返回三份文档概览。",
            properties = mapOf(
                "volume" to AgentToolSchema.enumString("默认 focus", "focus", "rapport", "memory", "briefs", "all"),
                "slug" to slug,
                "query" to AgentToolSchema.text("检索关键词", maxLength = 300),
                "max_chars" to AgentToolSchema.integer("返回字符上限", minimum = 1000, maximum = 32000),
            ),
        ))
        if (!writable) return@buildList
        add(agentToolDescriptor(
            name = BuiltinTool.MIND_UPDATE,
            description = "用户明确要求记住时更新个人文档。只保存稳定事实和偏好，不保存密码、令牌或验证码。替换和删除必须精确匹配唯一一行。",
            properties = mapOf(
                "volume" to volume,
                "action" to AgentToolSchema.enumString("追加、更新、替换或删除", "append", "upsert", "replace", "remove"),
                "section" to AgentToolSchema.text("主动跟进选正在跟进、近期动态、待办想法；提醒偏好选打扰时机、回复风格、偏好记录；长期记忆选核心记忆", maxLength = 80),
                "content" to AgentToolSchema.text("单行内容", maxLength = 3500),
                "old_text" to AgentToolSchema.text("原文整行，不含行号", maxLength = 3500),
                "expected_revision" to revision,
            ),
            required = listOf("volume", "action", "expected_revision"),
        ))
        add(agentToolDescriptor(
            name = BuiltinTool.MIND_WRITE_BRIEF,
            description = "将用户要求保存的调研摘要写入独立探索笔记。已有同名笔记时必须先读取版本。",
            properties = mapOf(
                "slug" to slug,
                "title" to AgentToolSchema.text("笔记标题", maxLength = 100),
                "content" to AgentToolSchema.text("笔记正文", maxLength = 12000),
                "expected_revision" to revision,
            ),
            required = listOf("slug", "title", "content"),
        ))
        add(agentToolDescriptor(
            name = BuiltinTool.MIND_FORGET,
            description = "仅按用户明确要求遗忘。指定 volume 与 query 精确删除唯一一行，或指定 brief_slug 删除一篇笔记。禁止模糊批量删除。",
            properties = mapOf(
                "volume" to volume,
                "query" to AgentToolSchema.text("原文整行，不含行号", maxLength = 3500),
                "brief_slug" to slug,
                "expected_revision" to revision,
            ),
            required = listOf("expected_revision"),
        ))
    }
}
