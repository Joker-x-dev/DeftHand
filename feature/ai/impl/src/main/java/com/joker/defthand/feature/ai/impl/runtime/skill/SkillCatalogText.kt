package com.joker.defthand.feature.ai.impl.runtime.skill

/**
 * 拼装技能目录。
 *
 * 每条给出标识、展示名、说明与示例说法，供模型自行判断该用哪个技能；
 * 是否命中完全由模型决定，目录只提供判断材料。只有同时具备处理器且已启用的技能进入目录，
 * 避免模型选中无法执行或已被用户关闭的能力。
 *
 * @param skills 全部技能
 * @return 目录文本，没有可执行技能时为空字符串
 * @author Joker.X
 */
internal fun buildSkillCatalog(skills: List<Skill>): String = skills
    .filter { skill -> skill.handler != null && skill.enabled }
    .joinToString("\n") { skill ->
        val examples = if (skill.examples.isEmpty()) {
            ""
        } else {
            "；用户常说：" + skill.examples.joinToString("、")
        }
        "- " + skill.id + "（" + skill.display + "）：" + skill.description + examples
    }
