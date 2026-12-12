package com.joker.defthand.feature.ai.impl.runtime.skill

/**
 * 技能来源。
 *
 * 内置技能随应用打包在 assets 中，只读且不能被用户删除；安装技能位于应用私有目录，
 * 由用户安装到本机，可单独卸载。来源只用于展示与卸载判定，不参与技能匹配。
 *
 * @author Joker.X
 */
enum class SkillOrigin {

    /** 随应用打包的内置技能。 */
    BUILTIN,

    /** 用户从外部安装到应用私有目录的技能。 */
    INSTALLED,
}

/**
 * 一个技能包。
 *
 * 技能以 SKILL.md 存放，文件头是扁平 YAML 风格元数据，正文是给模型看的执行说明。
 * 触发词、能力边界都写在技能里，代码只负责装载与匹配，不内嵌具体话术。
 *
 * @param id 技能标识（目录名）
 * @param name 技能名
 * @param display 展示名
 * @param description 一句话说明
 * @param examples 用户可能怎么说这件事，仅作为给模型的示例，不参与代码判断
 * @param handler 能力处理器标识，为空表示只提供提示词、不接管执行
 * @param body 正文说明
 * @param origin 技能来源
 * @param enabled 是否启用；关闭的技能不进入模型目录，也不参与按处理器查找
 * @author Joker.X
 */
data class Skill(
    val id: String,
    val name: String,
    val display: String,
    val description: String,
    val examples: List<String> = emptyList(),
    val handler: String? = null,
    val body: String = "",
    val origin: SkillOrigin = SkillOrigin.BUILTIN,
    val enabled: Boolean = true,
) {

    /**
     * 技能说明，用于拼进系统提示。
     *
     * @return 供模型阅读的说明文本
     * @author Joker.X
     */
    fun instructions(): String = buildString {
        append("【技能：").append(display.ifBlank { name }).append("】\n")
        if (description.isNotBlank()) append(description).append('\n')
        if (body.isNotBlank()) append(body)
    }
}
