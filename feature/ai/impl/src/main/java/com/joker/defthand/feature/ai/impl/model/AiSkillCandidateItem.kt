package com.joker.defthand.feature.ai.impl.model


/**
 * 安装弹层中的候选技能。
 *
 * @param id 技能标识
 * @param relativePath 技能目录在仓库内的相对路径
 * @author Joker.X
 */
internal data class AiSkillCandidateItem(
    val id: String,
    val relativePath: String,
)
