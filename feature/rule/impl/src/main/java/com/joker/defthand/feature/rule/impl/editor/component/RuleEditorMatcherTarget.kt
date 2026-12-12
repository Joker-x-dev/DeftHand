package com.joker.defthand.feature.rule.impl.editor.component

import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft

/**
 * 版本匹配器种类。
 *
 * @author Joker.X
 */
enum class RuleEditorMatcherKind {
    /** 版本号匹配器。 */
    VersionCode,

    /** 版本名匹配器。 */
    VersionName,
}

/**
 * 版本匹配器编辑缓冲。
 *
 * 弹层内的输入先落在缓冲里，点击确认才写回规则组草稿；包含与排除列表按「一行一个取值」维护。
 *
 * @param kind 匹配器种类
 * @param minimum 最小值，仅版本号匹配器使用
 * @param maximum 最大值，仅版本号匹配器使用
 * @param pattern 正则表达式，仅版本名匹配器使用
 * @param include 必须包含的取值
 * @param exclude 必须排除的取值
 * @author Joker.X
 */
data class RuleEditorMatcherTarget(
    val kind: RuleEditorMatcherKind,
    val minimum: String = "",
    val maximum: String = "",
    val pattern: String = "",
    val include: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
) {
    /**
     * 生成行内摘要。
     *
     * 摘要刻意只用符号与数字，避免为不同语言各写一套文案；为空表示匹配器尚未设置。
     *
     * @return 摘要文本，未设置时返回空字符串
     * @author Joker.X
     */
    fun compactText(): String {
        val parts = mutableListOf<String>()
        if (kind == RuleEditorMatcherKind.VersionCode) {
            val range = when {
                minimum.isNotEmpty() && maximum.isNotEmpty() -> "$minimum..$maximum"
                minimum.isNotEmpty() -> "≥$minimum"
                maximum.isNotEmpty() -> "≤$maximum"
                else -> null
            }
            range?.let { parts += it }
        } else if (pattern.isNotEmpty()) {
            parts += pattern
        }
        if (include.isNotEmpty()) parts += "+${include.size}"
        if (exclude.isNotEmpty()) parts += "-${exclude.size}"
        return parts.joinToString(separator = " ")
    }

    /**
     * 转换为整数匹配器草稿。
     *
     * @return 整数匹配器草稿
     * @author Joker.X
     */
    fun toIntMatcher(): IntMatcherDraft = IntMatcherDraft(
        minimum = minimum.ifEmpty { null },
        maximum = maximum.ifEmpty { null },
        include = include,
        exclude = exclude,
    )

    /**
     * 转换为字符串匹配器草稿。
     *
     * @return 字符串匹配器草稿
     * @author Joker.X
     */
    fun toStringMatcher(): StringMatcherDraft = StringMatcherDraft(
        pattern = pattern.ifEmpty { null },
        include = include,
        exclude = exclude,
    )

    companion object {
        /**
         * 由整数匹配器草稿构造编辑缓冲。
         *
         * @param matcher 整数匹配器草稿，为空时返回空缓冲
         * @return 编辑缓冲
         * @author Joker.X
         */
        fun of(matcher: IntMatcherDraft?): RuleEditorMatcherTarget = RuleEditorMatcherTarget(
            kind = RuleEditorMatcherKind.VersionCode,
            minimum = matcher?.minimum.orEmpty(),
            maximum = matcher?.maximum.orEmpty(),
            include = matcher?.include.orEmpty(),
            exclude = matcher?.exclude.orEmpty(),
        )

        /**
         * 由字符串匹配器草稿构造编辑缓冲。
         *
         * @param matcher 字符串匹配器草稿，为空时返回空缓冲
         * @return 编辑缓冲
         * @author Joker.X
         */
        fun of(matcher: StringMatcherDraft?): RuleEditorMatcherTarget = RuleEditorMatcherTarget(
            kind = RuleEditorMatcherKind.VersionName,
            pattern = matcher?.pattern.orEmpty(),
            include = matcher?.include.orEmpty(),
            exclude = matcher?.exclude.orEmpty(),
        )
    }
}
