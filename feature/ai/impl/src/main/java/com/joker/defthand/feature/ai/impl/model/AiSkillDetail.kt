package com.joker.defthand.feature.ai.impl.model


/**
 * 技能详情弹层数据。
 *
 * @param skill 选中的技能条目
 * @param body 技能说明正文，读取中或读取失败时为空字符串
 * @author Joker.X
 */
internal data class AiSkillDetail(
    val skill: AiSkillItem,
    val body: String,
)
