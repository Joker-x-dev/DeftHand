package com.joker.defthand.feature.ai.impl.model


/**
 * 等待确认覆盖的本地导入。
 *
 * 保留用户选中的 URI 与冲突技能标识：确认覆盖时按同一份文件重新走安装入口，
 * 覆盖语义由安装器统一判定，页面不自行比对目录内容。
 *
 * @param skillId 已存在的同名技能标识
 * @param uri 用户选中的技能包 content URI
 * @author Joker.X
 */
internal data class PendingSkillImportReplacement(
    val skillId: String,
    val uri: String,
)
