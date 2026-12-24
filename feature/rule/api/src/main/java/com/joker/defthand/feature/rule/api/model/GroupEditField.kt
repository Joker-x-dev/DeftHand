package com.joker.defthand.feature.rule.api.model

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组字段的适用作用域。
 *
 * 全局规则组与应用规则组的字段并不对等：作用范围、版本匹配只属于应用规则组，
 * 全局匹配开关与应用例外只属于全局规则组。页面据此跳过不属于当前作用域的字段，
 * 避免把不存在的字段写进订阅正文。
 *
 * @author Joker.X
 */
enum class EditFieldScope {
    /** 两种作用域都适用。 */
    Both,

    /** 仅应用规则组。 */
    AppOnly,

    /** 仅全局规则组。 */
    GlobalOnly,
    ;

    /**
     * 判断字段是否适用于指定作用域。
     *
     * @param scope 目标作用域
     * @return 适用时返回 true
     * @author Joker.X
     */
    fun matches(scope: RuleGroupScope): Boolean = when (this) {
        Both -> true
        AppOnly -> scope == RuleGroupScope.App
        GlobalOnly -> scope == RuleGroupScope.Global
    }
}

/**
 * 规则组文本与数值字段。
 *
 * 页面按 [advanced] 把字段分成「基础信息」与「高级参数」两个区块，按 [scope] 过滤作用域，
 * 因此不需要为每个字段单独写一行表单代码，也不会出现作用域串字段的问题。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID，为空时不展示
 * @param unitResId 单位资源 ID，为空时不展示
 * @param numeric 是否使用数字键盘
 * @param advanced 是否归入高级参数区块
 * @param scope 适用作用域
 * @author Joker.X
 */
enum class GroupTextField(
    @StringRes override val labelResId: Int,
    @StringRes override val hintResId: Int? = null,
    @StringRes override val unitResId: Int? = null,
    override val numeric: Boolean = false,
    val advanced: Boolean = false,
    val scope: EditFieldScope = EditFieldScope.Both,
) : EditorTextField, RuleEditorFieldKey {
    /** 规则组名称。 */
    NAME(RuleRes.string.rule_editor_field_name, RuleRes.string.rule_editor_field_name_hint),

    /** 规则组说明。 */
    DESC(RuleRes.string.rule_editor_field_desc),


    /** 规则组键。 */
    KEY(RuleRes.string.rule_editor_field_key, RuleRes.string.rule_editor_field_key_hint, numeric = true, advanced = true),

    /** 执行顺序。 */
    ORDER(RuleRes.string.rule_editor_field_order, RuleRes.string.rule_editor_field_order_hint, numeric = true, advanced = true),

    /** 匹配有效时长。 */
    MATCH_TIME(RuleRes.string.rule_editor_field_match_time, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 匹配延迟。 */
    MATCH_DELAY(RuleRes.string.rule_editor_field_match_delay, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 执行冷却。 */
    ACTION_CD(RuleRes.string.rule_editor_field_action_cd, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 共享执行冷却的规则键。 */
    ACTION_CD_KEY(RuleRes.string.rule_editor_field_action_cd_key, numeric = true, advanced = true),

    /** 执行延迟。 */
    ACTION_DELAY(RuleRes.string.rule_editor_field_action_delay, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 最大执行次数。 */
    ACTION_MAXIMUM(RuleRes.string.rule_editor_field_action_maximum, numeric = true, advanced = true),

    /** 共享执行次数的规则键。 */
    ACTION_MAXIMUM_KEY(RuleRes.string.rule_editor_field_action_maximum_key, numeric = true, advanced = true),

    /** 强制触发时长。 */
    FORCED_TIME(RuleRes.string.rule_editor_field_forced_time, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 优先级时长。 */
    PRIORITY_TIME(RuleRes.string.rule_editor_field_priority_time, unitResId = RuleRes.string.rule_editor_unit_millis, numeric = true, advanced = true),

    /** 优先级内最大执行次数。 */
    PRIORITY_ACTION_MAXIMUM(RuleRes.string.rule_editor_field_priority_action_maximum, numeric = true, advanced = true),
    ;

    /** 字段标识，与草稿属性名保持一致。 */
    override val key: String get() = name

    /**
     * 读取字段在规则组草稿中的当前文本。
     *
     * @param draft 规则组草稿
     * @return 当前文本，未填写时返回空字符串
     * @author Joker.X
     */
    fun valueOf(draft: GroupDraft): String = when (this) {
        NAME -> draft.name
        DESC -> draft.desc.orEmpty()
        KEY -> draft.key.orEmpty()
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
     * 把输入写回规则组草稿。
     *
     * @param draft 规则组草稿
     * @param value 输入内容
     * @return 写回后的规则组草稿
     * @author Joker.X
     */
    fun applyTo(draft: GroupDraft, value: String): GroupDraft {
        val text = value.trim()
        return when (this) {
            NAME -> draft.copy(name = text)
            DESC -> draft.copy(desc = text.ifEmpty { null })
            KEY -> draft.copy(key = text.ifEmpty { null })
            ORDER -> draft.copy(order = text.ifEmpty { null })
            MATCH_TIME -> draft.copy(matchTime = text.ifEmpty { null })
            MATCH_DELAY -> draft.copy(matchDelay = text.ifEmpty { null })
            ACTION_CD -> draft.copy(actionCd = text.ifEmpty { null })
            ACTION_CD_KEY -> draft.copy(actionCdKey = text.ifEmpty { null })
            ACTION_DELAY -> draft.copy(actionDelay = text.ifEmpty { null })
            ACTION_MAXIMUM -> draft.copy(actionMaximum = text.ifEmpty { null })
            ACTION_MAXIMUM_KEY -> draft.copy(actionMaximumKey = text.ifEmpty { null })
            FORCED_TIME -> draft.copy(forcedTime = text.ifEmpty { null })
            PRIORITY_TIME -> draft.copy(priorityTime = text.ifEmpty { null })
            PRIORITY_ACTION_MAXIMUM -> draft.copy(priorityActionMaximum = text.ifEmpty { null })
        }
    }

    companion object {
        /**
         * 指定作用域下的基础字段。
         *
         * @param scope 目标作用域
         * @return 基础字段列表
         * @author Joker.X
         */
        fun basicOf(scope: RuleGroupScope): List<GroupTextField> =
            entries.filter { !it.advanced && it.scope.matches(scope) }

        /**
         * 指定作用域下的高级字段。
         *
         * @param scope 目标作用域
         * @return 高级字段列表
         * @author Joker.X
         */
        fun advancedOf(scope: RuleGroupScope): List<GroupTextField> =
            entries.filter { it.advanced && it.scope.matches(scope) }
    }
}

/**
 * 规则组开关字段。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID，为空时不展示
 * @param advanced 是否归入高级参数区块
 * @param scope 适用作用域
 * @param defaultValue 未声明时页面展示的默认取值，与 gkd 的解析默认值一致
 * @author Joker.X
 */
enum class GroupSwitchField(
    @StringRes val labelResId: Int,
    @StringRes val hintResId: Int? = null,
    val advanced: Boolean = false,
    val scope: EditFieldScope = EditFieldScope.Both,
    val defaultValue: Boolean = false,
) : RuleEditorFieldKey {
    /** 规则组启用标记。 */

    /** 快速查询。 */
    FAST_QUERY(
        RuleRes.string.rule_editor_field_fast_query,
        RuleRes.string.rule_editor_field_fast_query_hint,
        advanced = true,
    ),

    /** 从根节点匹配。 */
    MATCH_ROOT(
        RuleRes.string.rule_editor_field_match_root,
        RuleRes.string.rule_editor_field_match_root_hint,
        advanced = true,
    ),


    /** 匹配任意应用，仅全局规则组；gkd 未声明时按 true 处理。 */
    MATCH_ANY_APP(
        RuleRes.string.rule_editor_field_match_any_app,
        RuleRes.string.rule_editor_field_match_any_app_hint,
        scope = EditFieldScope.GlobalOnly,
        defaultValue = true,
    ),

    /** 匹配系统应用，仅全局规则组。 */
    MATCH_SYSTEM_APP(
        RuleRes.string.rule_editor_field_match_system_app,
        advanced = true,
        scope = EditFieldScope.GlobalOnly,
    ),

    /** 匹配桌面，仅全局规则组。 */
    MATCH_LAUNCHER(
        RuleRes.string.rule_editor_field_match_launcher,
        advanced = true,
        scope = EditFieldScope.GlobalOnly,
    ),
    ;

    /** 字段标识，与草稿属性名保持一致。 */
    override val key: String get() = name

    /**
     * 读取字段当前取值，未声明时返回 [defaultValue]。
     *
     * @param draft 规则组草稿
     * @return 页面应展示的开关状态
     * @author Joker.X
     */
    fun valueOf(draft: GroupDraft): Boolean = when (this) {
        FAST_QUERY -> draft.fastQuery ?: defaultValue
        MATCH_ROOT -> draft.matchRoot ?: defaultValue
        MATCH_ANY_APP -> draft.matchAnyApp ?: defaultValue
        MATCH_SYSTEM_APP -> draft.matchSystemApp ?: defaultValue
        MATCH_LAUNCHER -> draft.matchLauncher ?: defaultValue
    }

    /**
     * 把开关状态写回规则组草稿。
     *
     * 开关一旦被用户操作就写入显式取值，不再保持「未声明」；对于 `matchAnyApp` 这类
     * 未声明等价于 true 的字段，写回 false 才不会丢失用户意图。
     *
     * @param draft 规则组草稿
     * @param value 开关状态
     * @return 写回后的规则组草稿
     * @author Joker.X
     */
    fun applyTo(draft: GroupDraft, value: Boolean): GroupDraft = when (this) {
        FAST_QUERY -> draft.copy(fastQuery = value)
        MATCH_ROOT -> draft.copy(matchRoot = value)
        MATCH_ANY_APP -> draft.copy(matchAnyApp = value)
        MATCH_SYSTEM_APP -> draft.copy(matchSystemApp = value)
        MATCH_LAUNCHER -> draft.copy(matchLauncher = value)
    }

    companion object {
        /**
         * 指定作用域下的基础开关字段。
         *
         * @param scope 目标作用域
         * @return 基础开关字段列表
         * @author Joker.X
         */
        fun basicOf(scope: RuleGroupScope): List<GroupSwitchField> =
            entries.filter { !it.advanced && it.scope.matches(scope) }

        /**
         * 指定作用域下的高级开关字段。
         *
         * @param scope 目标作用域
         * @return 高级开关字段列表
         * @author Joker.X
         */
        fun advancedOf(scope: RuleGroupScope): List<GroupSwitchField> =
            entries.filter { it.advanced && it.scope.matches(scope) }
    }
}

/**
 * 规则组中可编辑的字符串列表字段。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 字段说明资源 ID，为空时不展示
 * @param scope 适用作用域
 * @author Joker.X
 */
enum class GroupListField(
    @StringRes val labelResId: Int,
    @StringRes val hintResId: Int? = null,
    val scope: EditFieldScope = EditFieldScope.Both,
) : RuleEditorFieldKey {
    /** 生效界面。 */
    ACTIVITY_IDS(RuleRes.string.rule_editor_list_activity_ids, RuleRes.string.rule_editor_list_activity_ids_hint, EditFieldScope.AppOnly),

    /** 排除界面。 */
    EXCLUDE_ACTIVITY_IDS(RuleRes.string.rule_editor_list_exclude_activity_ids, scope = EditFieldScope.AppOnly),
    ;

    /** 字段标识，与草稿属性名保持一致。 */
    override val key: String get() = name

    /**
     * 读取字段当前列表。
     *
     * @param draft 规则组草稿
     * @return 列表取值
     * @author Joker.X
     */
    fun valueOf(draft: GroupDraft): List<String> = when (this) {
        ACTIVITY_IDS -> draft.activityIds.orEmpty()
        EXCLUDE_ACTIVITY_IDS -> draft.excludeActivityIds.orEmpty()
    }

    /**
     * 把列表写回规则组草稿。
     *
     * 列表在页面上始终是可编辑状态：清空后写回空列表而不是 null，表示「显式覆盖为无限制」。
     * 只有从未被编辑过的字段才保持 null（跟随规则组语义），因此这里只在列表与原始取值不同时生效。
     *
     * @param draft 规则组草稿
     * @param values 列表取值
     * @return 写回后的规则组草稿
     * @author Joker.X
     */
    fun applyTo(draft: GroupDraft, values: List<String>): GroupDraft = when (this) {
        ACTIVITY_IDS -> draft.copy(activityIds = values)
        EXCLUDE_ACTIVITY_IDS -> draft.copy(excludeActivityIds = values)
    }
}

/**
 * 规则组编辑页字段，按页面展示顺序排列。
 *
 * 枚举顺序与表单注册顺序一致，校验结果与字段错误映射按此顺序产出，保存定位首个错误字段
 * 也依赖同一顺序。作用域不匹配的字段由 [scope] 标记，不参与校验与展示。
 *
 * @param labelResId 字段标签资源 ID
 * @param scope 适用作用域
 * @param advanced 是否归入高级参数折叠区
 * @author Joker.X
 */
enum class GroupField(
    @StringRes val labelResId: Int,
    val scope: EditFieldScope = EditFieldScope.Both,
    val advanced: Boolean = false,
) : RuleEditorFieldKey {
    /** 规则组名称。 */
    NAME(RuleRes.string.rule_editor_field_name),

    /** 规则组说明。 */
    DESC(RuleRes.string.rule_editor_field_desc),

    /** 组内规则列表。 */
    RULES(RuleRes.string.rule_editor_group_section_rules),

    /** 再次触发条件。 */
    RESET_MATCH(RuleRes.string.rule_editor_group_reset_match),

    /** 生效界面，仅应用规则组。 */
    ACTIVITY_IDS(RuleRes.string.rule_editor_list_activity_ids, EditFieldScope.AppOnly),

    /** 排除界面，仅应用规则组。 */
    EXCLUDE_ACTIVITY_IDS(RuleRes.string.rule_editor_list_exclude_activity_ids, EditFieldScope.AppOnly),

    /** 匹配任意应用，仅全局规则组的基础开关。 */
    MATCH_ANY_APP(RuleRes.string.rule_editor_field_match_any_app, EditFieldScope.GlobalOnly),

    /** 规则组键。 */
    KEY(RuleRes.string.rule_editor_field_key, advanced = true),

    /** 最大执行次数。 */
    ACTION_MAXIMUM(RuleRes.string.rule_editor_field_action_maximum, advanced = true),

    /** 匹配有效时长。 */
    MATCH_TIME(RuleRes.string.rule_editor_field_match_time, advanced = true),

    /** 执行顺序。 */
    ORDER(RuleRes.string.rule_editor_field_order, advanced = true),

    /** 优先级时长。 */
    PRIORITY_TIME(RuleRes.string.rule_editor_field_priority_time, advanced = true),

    /** 共享执行次数的规则键。 */
    ACTION_MAXIMUM_KEY(RuleRes.string.rule_editor_field_action_maximum_key, advanced = true),

    /** 强制触发时长。 */
    FORCED_TIME(RuleRes.string.rule_editor_field_forced_time, advanced = true),

    /** 执行延迟。 */
    ACTION_DELAY(RuleRes.string.rule_editor_field_action_delay, advanced = true),

    /** 执行冷却。 */
    ACTION_CD(RuleRes.string.rule_editor_field_action_cd, advanced = true),

    /** 匹配延迟。 */
    MATCH_DELAY(RuleRes.string.rule_editor_field_match_delay, advanced = true),

    /** 共享执行冷却的规则键。 */
    ACTION_CD_KEY(RuleRes.string.rule_editor_field_action_cd_key, advanced = true),

    /** 优先级内最大执行次数。 */
    PRIORITY_ACTION_MAXIMUM(RuleRes.string.rule_editor_field_priority_action_maximum, advanced = true),

    /** 快速查询。 */
    FAST_QUERY(RuleRes.string.rule_editor_field_fast_query, advanced = true),

    /** 从根节点匹配。 */
    MATCH_ROOT(RuleRes.string.rule_editor_field_match_root, advanced = true),

    /** 匹配系统应用，仅全局规则组。 */
    MATCH_SYSTEM_APP(RuleRes.string.rule_editor_field_match_system_app, EditFieldScope.GlobalOnly, advanced = true),

    /** 匹配桌面，仅全局规则组。 */
    MATCH_LAUNCHER(RuleRes.string.rule_editor_field_match_launcher, EditFieldScope.GlobalOnly, advanced = true),

    /** 版本号匹配器，仅应用规则组。 */
    VERSION_CODE(RuleRes.string.rule_editor_matcher_version_code, EditFieldScope.AppOnly),

    /** 版本名匹配器，仅应用规则组。 */
    VERSION_NAME(RuleRes.string.rule_editor_matcher_version_name, EditFieldScope.AppOnly),

    /** 应用例外列表，仅全局规则组。 */
    APPS(RuleRes.string.rule_editor_group_field_app_exceptions, EditFieldScope.GlobalOnly),
    ;

    /** 字段标识，与页面字段名称保持一致。 */
    override val key: String get() = name

    /**
     * 判断字段在当前草稿下是否必填。
     *
     * 规则组名称必填，其余字段均可留空。
     *
     * @param draft 规则组草稿
     * @return 必填时返回 true
     * @author Joker.X
     */
    fun isRequired(draft: GroupDraft): Boolean = this == GroupField.NAME
}
