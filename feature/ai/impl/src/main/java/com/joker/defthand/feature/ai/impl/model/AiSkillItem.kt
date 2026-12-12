package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.skill.SkillOrigin

/**
 * 技能列表条目。
 *
 * 页面只渲染本模型：技能本体由技能引擎装载，条目把展示需要的信息与来源、启用状态、
 * 可卸载性一次性算好，Content 不再回读引擎或文件。
 *
 * @param id 技能标识
 * @param name 技能名
 * @param display 展示名
 * @param description 一句话说明
 * @param examples 用户可能的说法，用于详情弹窗展示
 * @param origin 技能来源
 * @param enabled 是否启用
 * @param removable 是否可卸载；内置技能不可卸载
 * @param resourceCount 技能目录内的资源数量
 * @author Joker.X
 */
internal data class AiSkillItem(
    val id: String,
    val name: String,
    val display: String,
    val description: String,
    val examples: List<String>,
    val origin: SkillOrigin,
    val enabled: Boolean,
    val removable: Boolean,
    val resourceCount: Int,
) {

    /** 是否为安装技能。 */
    val installed: Boolean
        get() = origin == SkillOrigin.INSTALLED
}
