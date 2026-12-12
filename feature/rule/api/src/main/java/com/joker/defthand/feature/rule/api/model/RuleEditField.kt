package com.joker.defthand.feature.rule.api.model

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则表单中可渲染的文本字段契约。
 *
 * 规则组表单与规则表单共用同一套输入行渲染，字段集合以本接口抽象：页面只依赖标签、说明、单位与键盘类型，
 * 不需要知道字段属于哪一份枚举。
 *
 * @author Joker.X
 */
interface EditorTextField {
    /** 字段标签资源 ID。 */
    @get:StringRes
    val labelResId: Int

    /** 字段说明资源 ID，为空时不展示。 */
    @get:StringRes
    val hintResId: Int?

    /** 单位资源 ID，为空时不展示。 */
    @get:StringRes
    val unitResId: Int?

    /** 是否使用数字键盘。 */
    val numeric: Boolean
}

/**
 * 规则自身文本字段。
 *
 * 这些字段不参与向上继承，始终写在规则上。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID
 * @author Joker.X
 */
enum class RuleTextField(
    @StringRes override val labelResId: Int,
    @StringRes override val hintResId: Int? = null,
) : EditorTextField {
    /** 规则键。 */
    KEY(RuleRes.string.rule_editor_field_rule_key),

    /** 规则名称。 */
    NAME(RuleRes.string.rule_editor_field_name),
    ;

    override val unitResId: Int? get() = null

    override val numeric: Boolean
        get() = this == KEY

    /**
     * 读取字段当前取值。
     *
     * @param draft 规则草稿
     * @return 当前文本，未填写时返回空字符串
     * @author Joker.X
     */
    fun valueOf(draft: RuleDraft): String = when (this) {
        KEY -> draft.key.orEmpty()
        NAME -> draft.name.orEmpty()
    }

    /**
     * 把输入写回规则草稿。
     *
     * @param draft 规则草稿
     * @param value 输入内容
     * @return 写回后的规则草稿
     * @author Joker.X
     */
    fun applyTo(draft: RuleDraft, value: String): RuleDraft {
        val text = value.trim()
        return when (this) {
            KEY -> draft.copy(key = text.ifEmpty { null })
            NAME -> draft.copy(name = text.ifEmpty { null })
        }
    }
}

/**
 * 规则可继承的数值字段。
 *
 * gkd 的解析链是 `规则级 ?: 规则组级 ?: 默认值`，因此**留空表示跟随规则组**，
 * 填写 0 与留空语义不同（0 是显式取值）。页面在字段下方展示规则组当前取值，便于用户判断是否需要覆盖。
 *
 * @param labelResId 字段标签资源 ID
 * @param unitResId 单位资源 ID
 * @author Joker.X
 */
enum class RuleInheritNumberField(
    @StringRes override val labelResId: Int,
    @StringRes override val unitResId: Int? = null,
) : EditorTextField {
    /** 执行顺序。 */
    ORDER(RuleRes.string.rule_editor_field_order),

    /** 匹配有效时长。 */
    MATCH_TIME(RuleRes.string.rule_editor_field_match_time, RuleRes.string.rule_editor_unit_millis),

    /** 匹配延迟。 */
    MATCH_DELAY(RuleRes.string.rule_editor_field_match_delay, RuleRes.string.rule_editor_unit_millis),

    /** 执行冷却。 */
    ACTION_CD(RuleRes.string.rule_editor_field_action_cd, RuleRes.string.rule_editor_unit_millis),

    /** 共享执行冷却的规则键。 */
    ACTION_CD_KEY(RuleRes.string.rule_editor_field_action_cd_key),

    /** 执行延迟。 */
    ACTION_DELAY(RuleRes.string.rule_editor_field_action_delay, RuleRes.string.rule_editor_unit_millis),

    /** 最大执行次数。 */
    ACTION_MAXIMUM(RuleRes.string.rule_editor_field_action_maximum),

    /** 共享执行次数的规则键。 */
    ACTION_MAXIMUM_KEY(RuleRes.string.rule_editor_field_action_maximum_key),

    /** 强制触发时长。 */
    FORCED_TIME(RuleRes.string.rule_editor_field_forced_time, RuleRes.string.rule_editor_unit_millis),

    /** 优先级时长。 */
    PRIORITY_TIME(RuleRes.string.rule_editor_field_priority_time, RuleRes.string.rule_editor_unit_millis),

    /** 优先级内最大执行次数。 */
    PRIORITY_ACTION_MAXIMUM(RuleRes.string.rule_editor_field_priority_action_maximum),
    ;

    override val hintResId: Int? get() = RuleRes.string.rule_editor_rule_advanced_hint

    override val numeric: Boolean
        get() = true

    /**
     * 读取字段当前取值。
     *
     * @param draft 规则草稿
     * @return 当前文本，未声明时返回空字符串
     * @author Joker.X
     */
    fun valueOf(draft: RuleDraft): String = when (this) {
        ORDER -> draft.order.orEmpty()
        MATCH_TIME -> draft.matchTime.orEmpty()
        MATCH_DELAY -> draft.matchDelay.orEmpty()
        ACTION_CD -> draft.actionCd.orEmpty()
        ACTION_CD_KEY -> draft.actionCdKey.orEmpty()
        ACTION_DELAY -> draft.actionDelay.orEmpty()
        ACTION_MAXIMUM -> draft.actionMaximum.orEmpty()
        ACTION_MAXIMUM_KEY -> draft.actionMaximumKey.orEmpty()
        FORCED_TIME -> draft.forcedTime.orEmpty()
        PRIORITY_TIME -> draft.priorityTime.orEmpty()
        PRIORITY_ACTION_MAXIMUM -> draft.priorityActionMaximum.orEmpty()
    }

    /**
     * 把输入写回规则草稿，空文本表示重新跟随规则组。
     *
     * @param draft 规则草稿
     * @param value 输入内容
     * @return 写回后的规则草稿
     * @author Joker.X
     */
    fun applyTo(draft: RuleDraft, value: String): RuleDraft {
        val text = value.trim().ifEmpty { null }
        return when (this) {
            ORDER -> draft.copy(order = text)
            MATCH_TIME -> draft.copy(matchTime = text)
            MATCH_DELAY -> draft.copy(matchDelay = text)
            ACTION_CD -> draft.copy(actionCd = text)
            ACTION_CD_KEY -> draft.copy(actionCdKey = text)
            ACTION_DELAY -> draft.copy(actionDelay = text)
            ACTION_MAXIMUM -> draft.copy(actionMaximum = text)
            ACTION_MAXIMUM_KEY -> draft.copy(actionMaximumKey = text)
            FORCED_TIME -> draft.copy(forcedTime = text)
            PRIORITY_TIME -> draft.copy(priorityTime = text)
            PRIORITY_ACTION_MAXIMUM -> draft.copy(priorityActionMaximum = text)
        }
    }

    /**
     * 读取规则组中该字段的取值，用于展示「跟随规则组」的实际结果。
     *
     * @param group 所属规则组草稿
     * @return 规则组取值，未声明时返回空字符串
     * @author Joker.X
     */
    fun groupValueOf(group: GroupDraft?): String {
        val draft = group ?: return ""
        return when (this) {
            ORDER -> draft.order
            MATCH_TIME -> draft.matchTime
            MATCH_DELAY -> draft.matchDelay
            ACTION_CD -> draft.actionCd
            ACTION_CD_KEY -> draft.actionCdKey
            ACTION_DELAY -> draft.actionDelay
            ACTION_MAXIMUM -> draft.actionMaximum
            ACTION_MAXIMUM_KEY -> draft.actionMaximumKey
            FORCED_TIME -> draft.forcedTime
            PRIORITY_TIME -> draft.priorityTime
            PRIORITY_ACTION_MAXIMUM -> draft.priorityActionMaximum
        }.orEmpty()
    }
}

/**
 * 规则可继承的三态开关字段。
 *
 * 未声明表示跟随规则组，与显式 `false` 语义不同，因此页面必须使用三态控件而不是普通开关。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID
 * @param scope 适用作用域
 * @author Joker.X
 */
enum class RuleInheritSwitchField(
    @StringRes val labelResId: Int,
    @StringRes val hintResId: Int? = null,
    val scope: EditFieldScope = EditFieldScope.Both,
) {
    /** 快速查询。 */
    FAST_QUERY(RuleRes.string.rule_editor_field_fast_query, RuleRes.string.rule_editor_field_fast_query_hint),

    /** 从根节点匹配。 */
    MATCH_ROOT(RuleRes.string.rule_editor_field_match_root, RuleRes.string.rule_editor_field_match_root_hint),

    /** 匹配任意应用，仅全局规则。 */
    MATCH_ANY_APP(RuleRes.string.rule_editor_field_match_any_app, scope = EditFieldScope.GlobalOnly),

    /** 匹配系统应用，仅全局规则。 */
    MATCH_SYSTEM_APP(RuleRes.string.rule_editor_field_match_system_app, scope = EditFieldScope.GlobalOnly),

    /** 匹配桌面，仅全局规则。 */
    MATCH_LAUNCHER(RuleRes.string.rule_editor_field_match_launcher, scope = EditFieldScope.GlobalOnly),
    ;

    /**
     * 读取字段当前取值。
     *
     * @param draft 规则草稿
     * @return 未声明时返回 null
     * @author Joker.X
     */
    fun valueOf(draft: RuleDraft): Boolean? = when (this) {
        FAST_QUERY -> draft.fastQuery
        MATCH_ROOT -> draft.matchRoot
        MATCH_ANY_APP -> draft.matchAnyApp
        MATCH_SYSTEM_APP -> draft.matchSystemApp
        MATCH_LAUNCHER -> draft.matchLauncher
    }

    /**
     * 把三态取值写回规则草稿。
     *
     * @param draft 规则草稿
     * @param value 取值，null 表示重新跟随规则组
     * @return 写回后的规则草稿
     * @author Joker.X
     */
    fun applyTo(draft: RuleDraft, value: Boolean?): RuleDraft = when (this) {
        FAST_QUERY -> draft.copy(fastQuery = value)
        MATCH_ROOT -> draft.copy(matchRoot = value)
        MATCH_ANY_APP -> draft.copy(matchAnyApp = value)
        MATCH_SYSTEM_APP -> draft.copy(matchSystemApp = value)
        MATCH_LAUNCHER -> draft.copy(matchLauncher = value)
    }

    /**
     * 读取规则组中该字段的取值。
     *
     * @param group 所属规则组草稿
     * @return 规则组取值，未声明时返回 null
     * @author Joker.X
     */
    fun groupValueOf(group: GroupDraft?): Boolean? {
        val draft = group ?: return null
        return when (this) {
            FAST_QUERY -> draft.fastQuery
            MATCH_ROOT -> draft.matchRoot
            MATCH_ANY_APP -> draft.matchAnyApp
            MATCH_SYSTEM_APP -> draft.matchSystemApp
            MATCH_LAUNCHER -> draft.matchLauncher
        }
    }

    companion object {
        /**
         * 指定作用域下的可继承开关字段。
         *
         * @param scope 目标作用域
         * @return 字段列表
         * @author Joker.X
         */
        fun of(scope: RuleGroupScope): List<RuleInheritSwitchField> =
            entries.filter { it.scope.matches(scope) }
    }
}

/**
 * 规则中的字符串列表字段。
 *
 * 页面地址与版本约束可以继承规则组，此时「空列表」与「未声明」语义不同：
 * 未声明表示跟随规则组，空列表表示显式覆盖为无限制，因此这类字段需要一个显式的覆盖开关；
 * 快照与示例地址只属于规则自身，直接编辑即可。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID
 * @param inheritable 是否属于可继承字段
 * @param scope 适用作用域
 * @author Joker.X
 */
enum class RuleListField(
    @StringRes val labelResId: Int,
    @StringRes val hintResId: Int? = null,
    val inheritable: Boolean = false,
    val scope: EditFieldScope = EditFieldScope.Both,
) {
    /** 生效界面，可继承。 */
    ACTIVITY_IDS(
        RuleRes.string.rule_editor_list_activity_ids,
        RuleRes.string.rule_editor_list_activity_ids_hint,
        inheritable = true,
        scope = EditFieldScope.AppOnly,
    ),

    /** 排除界面，可继承。 */
    EXCLUDE_ACTIVITY_IDS(
        RuleRes.string.rule_editor_list_exclude_activity_ids,
        inheritable = true,
        scope = EditFieldScope.AppOnly,
    ),



    ;

    /**
     * 读取字段当前列表。
     *
     * @param draft 规则草稿
     * @return 列表取值，未声明时返回空列表
     * @author Joker.X
     */
    fun valueOf(draft: RuleDraft): List<String> = when (this) {
        ACTIVITY_IDS -> draft.activityIds.orEmpty()
        EXCLUDE_ACTIVITY_IDS -> draft.excludeActivityIds.orEmpty()
    }

    /**
     * 读取字段是否已被显式声明。
     *
     * @param draft 规则草稿
     * @return 已声明时返回 true
     * @author Joker.X
     */
    fun isDeclared(draft: RuleDraft): Boolean = when (this) {
        ACTIVITY_IDS -> draft.activityIds != null
        EXCLUDE_ACTIVITY_IDS -> draft.excludeActivityIds != null
    }

    /**
     * 把列表写回规则草稿。
     *
     * @param draft 规则草稿
     * @param values 列表取值，null 表示重新跟随规则组
     * @return 写回后的规则草稿
     * @author Joker.X
     */
    fun applyTo(draft: RuleDraft, values: List<String>?): RuleDraft = when (this) {
        ACTIVITY_IDS -> draft.copy(activityIds = values)
        EXCLUDE_ACTIVITY_IDS -> draft.copy(excludeActivityIds = values)
    }

    /**
     * 读取规则组中该字段的取值，用于展示「跟随规则组」的实际结果。
     *
     * @param group 所属规则组草稿
     * @return 规则组取值
     * @author Joker.X
     */
    fun groupValueOf(group: GroupDraft?): List<String> {
        val draft = group ?: return emptyList()
        return when (this) {
            ACTIVITY_IDS -> draft.activityIds.orEmpty()
            EXCLUDE_ACTIVITY_IDS -> draft.excludeActivityIds.orEmpty()
        }
    }

    companion object {
        /**
         * 指定作用域下的列表字段。
         *
         * @param scope 目标作用域
         * @return 字段列表
         * @author Joker.X
         */
        fun of(scope: RuleGroupScope): List<RuleListField> =
            entries.filter { it.scope.matches(scope) }
    }
}

/**
 * 规则可继承的版本匹配器字段。
 *
 * @param labelResId 字段标签资源 ID
 * @param scope 适用作用域
 * @author Joker.X
 */
enum class RuleMatcherField(
    @StringRes val labelResId: Int,
    val scope: EditFieldScope = EditFieldScope.AppOnly,
) {
    /** 版本号匹配器。 */
    VERSION_CODE(RuleRes.string.rule_editor_matcher_version_code),

    /** 版本名匹配器。 */
    VERSION_NAME(RuleRes.string.rule_editor_matcher_version_name),
    ;

    /**
     * 读取规则组中该匹配器的摘要文本来源。
     *
     * @param group 所属规则组草稿
     * @return 版本号或版本名匹配器草稿
     * @author Joker.X
     */
    fun groupMatcherOf(group: GroupDraft?): Any? {
        val draft = group ?: return null
        return when (this) {
            VERSION_CODE -> draft.versionCode
            VERSION_NAME -> draft.versionName
        }
    }

    companion object {
        /**
         * 指定作用域下的匹配器字段。
         *
         * @param scope 目标作用域
         * @return 字段列表
         * @author Joker.X
         */
        fun of(scope: RuleGroupScope): List<RuleMatcherField> =
            entries.filter { it.scope.matches(scope) }
    }
}

/**
 * 选择器字段。
 *
 * @param key 草稿与校验使用的字段名
 * @param labelResId 字段标题资源 ID
 * @param hintResId 字段说明资源 ID
 * @author Joker.X
 */
enum class RuleSelectorField(
    val key: String,
    @StringRes val labelResId: Int,
    @StringRes val hintResId: Int,
) {
    /** 必须全部命中。 */
    MATCHES("matches", RuleRes.string.rule_editor_rule_section_selectors, RuleRes.string.rule_editor_rule_matches_hint),

    /** 任一命中即可。 */
    ANY_MATCHES("anyMatches", RuleRes.string.rule_editor_rule_section_selectors, RuleRes.string.rule_editor_rule_any_matches_hint),

    /** 必须不命中。 */
    EXCLUDE_MATCHES(
        "excludeMatches",
        RuleRes.string.rule_editor_rule_section_selectors,
        RuleRes.string.rule_editor_rule_exclude_matches_hint,
    ),

    /** 全部不可命中。 */
    EXCLUDE_ALL_MATCHES(
        "excludeAllMatches",
        RuleRes.string.rule_editor_rule_section_selectors,
        RuleRes.string.rule_editor_rule_exclude_all_matches_hint,
    ),
    ;

    /**
     * 读取字段当前选择器列表。
     *
     * @param draft 规则草稿
     * @return 选择器列表
     * @author Joker.X
     */
    fun valueOf(draft: RuleDraft): List<String> = when (this) {
        MATCHES -> draft.matches
        ANY_MATCHES -> draft.anyMatches
        EXCLUDE_MATCHES -> draft.excludeMatches
        EXCLUDE_ALL_MATCHES -> draft.excludeAllMatches
    }

    /**
     * 把选择器列表写回规则草稿。
     *
     * @param draft 规则草稿
     * @param values 选择器列表
     * @return 写回后的规则草稿
     * @author Joker.X
     */
    fun applyTo(draft: RuleDraft, values: List<String>): RuleDraft = when (this) {
        MATCHES -> draft.copy(matches = values)
        ANY_MATCHES -> draft.copy(anyMatches = values)
        EXCLUDE_MATCHES -> draft.copy(excludeMatches = values)
        EXCLUDE_ALL_MATCHES -> draft.copy(excludeAllMatches = values)
    }

    companion object {
        /**
         * 按字段名查找选择器字段。
         *
         * @param key 字段名
         * @return 选择器字段，未匹配时返回 null
         * @author Joker.X
         */
        fun ofKey(key: String): RuleSelectorField? = entries.find { it.key == key }
    }
}
