package com.joker.defthand.feature.rule.api.model

/**
 * 校验问题可定位的编辑字段。
 *
 * 规则页、规则组页与订阅页共享同一套问题定位模型，各页面用各自的字段枚举实现本接口，
 * 校验结果无需再依赖字符串字段名即可关联到具体表单项。
 *
 * @author Joker.X
 */
interface RuleEditorFieldKey {
    /** 字段标识，与草稿属性名保持一致。 */
    val key: String
}

/**
 * 规则编辑页字段，按页面展示顺序排列。
 *
 * 枚举顺序即表单顺序：校验结果与字段错误映射都按此顺序产出，保存时定位首个错误字段
 * 也依赖 [AppFormItems] 中相同的注册顺序。
 *
 * @param key 字段标识，与草稿属性名保持一致
 * @author Joker.X
 */
enum class RuleField(override val key: String) : RuleEditorFieldKey {
    /** 规则键。 */
    KEY("key"),

    /** 规则名称。 */
    NAME("name"),

    /** 必须全部命中的选择器。 */
    MATCHES("matches"),

    /** 执行动作。 */
    ACTION("action"),

    /** 点击坐标。 */
    POSITION("position"),

    /** 滑动参数。 */
    SWIPE_ARG("swipeArg"),

    /** 生效界面。 */
    ACTIVITY_IDS("activityIds"),

    /** 排除界面。 */
    EXCLUDE_ACTIVITY_IDS("excludeActivityIds"),

    /** 前置键。 */
    PRE_KEYS("preKeys"),

    /** 必须不命中的选择器。 */
    EXCLUDE_MATCHES("excludeMatches"),

    /** 任一命中即可的选择器。 */
    ANY_MATCHES("anyMatches"),

    /** 全部不可命中的选择器。 */
    EXCLUDE_ALL_MATCHES("excludeAllMatches"),

    /** 执行顺序。 */
    ORDER("order"),

    /** 优先级时长。 */
    PRIORITY_TIME("priorityTime"),

    /** 最大执行次数。 */
    ACTION_MAXIMUM("actionMaximum"),

    /** 匹配有效时长。 */
    MATCH_TIME("matchTime"),

    /** 执行延迟。 */
    ACTION_DELAY("actionDelay"),

    /** 强制触发时长。 */
    FORCED_TIME("forcedTime"),

    /** 执行冷却。 */
    ACTION_CD("actionCd"),

    /** 匹配延迟。 */
    MATCH_DELAY("matchDelay"),

    /** 共享执行次数的规则键。 */
    ACTION_MAXIMUM_KEY("actionMaximumKey"),

    /** 共享执行冷却的规则键。 */
    ACTION_CD_KEY("actionCdKey"),

    /** 优先级内最大执行次数。 */
    PRIORITY_ACTION_MAXIMUM("priorityActionMaximum"),

    /** 快速查询。 */
    FAST_QUERY("fastQuery"),

    /** 从根节点匹配。 */
    MATCH_ROOT("matchRoot"),

    /** 匹配任意应用。 */
    MATCH_ANY_APP("matchAnyApp"),

    /** 匹配系统应用。 */
    MATCH_SYSTEM_APP("matchSystemApp"),

    /** 匹配桌面。 */
    MATCH_LAUNCHER("matchLauncher"),

    /** 版本号匹配器。 */
    VERSION_CODE("versionCode"),

    /** 版本名匹配器。 */
    VERSION_NAME("versionName"),

    /** 应用例外覆盖开关。 */
    APPS("apps"),

    /** 应用例外列表。 */
    APP_EXCEPTIONS("appExceptions"),
    ;

    /**
     * 判断字段在当前草稿下是否必填。
     *
     * 条件必填与校验共用同一判断：规则键始终必填，滑动动作要求声明滑动参数，其它字段均非必填。
     *
     * @param draft 规则草稿
     * @return 必填时返回 true
     * @author Joker.X
     */
    fun isRequired(draft: RuleDraft): Boolean = when (this) {
        KEY -> true
        SWIPE_ARG -> RuleEditorOptions.needsSwipeArgument(draft.action)
        else -> false
    }

    companion object {
        /** 规则文本字段到表单字段的映射。 */
        fun of(field: RuleTextField): RuleField = when (field) {
            RuleTextField.KEY -> KEY
            RuleTextField.NAME -> NAME
        }

        /** 可继承数值字段到表单字段的映射。 */
        fun of(field: RuleInheritNumberField): RuleField = when (field) {
            RuleInheritNumberField.ORDER -> ORDER
            RuleInheritNumberField.MATCH_TIME -> MATCH_TIME
            RuleInheritNumberField.MATCH_DELAY -> MATCH_DELAY
            RuleInheritNumberField.ACTION_CD -> ACTION_CD
            RuleInheritNumberField.ACTION_CD_KEY -> ACTION_CD_KEY
            RuleInheritNumberField.ACTION_DELAY -> ACTION_DELAY
            RuleInheritNumberField.ACTION_MAXIMUM -> ACTION_MAXIMUM
            RuleInheritNumberField.ACTION_MAXIMUM_KEY -> ACTION_MAXIMUM_KEY
            RuleInheritNumberField.FORCED_TIME -> FORCED_TIME
            RuleInheritNumberField.PRIORITY_TIME -> PRIORITY_TIME
            RuleInheritNumberField.PRIORITY_ACTION_MAXIMUM -> PRIORITY_ACTION_MAXIMUM
        }

        /** 可继承三态开关字段到表单字段的映射。 */
        fun of(field: RuleInheritSwitchField): RuleField = when (field) {
            RuleInheritSwitchField.FAST_QUERY -> FAST_QUERY
            RuleInheritSwitchField.MATCH_ROOT -> MATCH_ROOT
            RuleInheritSwitchField.MATCH_ANY_APP -> MATCH_ANY_APP
            RuleInheritSwitchField.MATCH_SYSTEM_APP -> MATCH_SYSTEM_APP
            RuleInheritSwitchField.MATCH_LAUNCHER -> MATCH_LAUNCHER
        }

        /** 可继承列表字段到表单字段的映射。 */
        fun of(field: RuleListField): RuleField = when (field) {
            RuleListField.ACTIVITY_IDS -> ACTIVITY_IDS
            RuleListField.EXCLUDE_ACTIVITY_IDS -> EXCLUDE_ACTIVITY_IDS
        }

        /** 版本匹配器字段到表单字段的映射。 */
        fun of(field: RuleMatcherField): RuleField = when (field) {
            RuleMatcherField.VERSION_CODE -> VERSION_CODE
            RuleMatcherField.VERSION_NAME -> VERSION_NAME
        }

        /** 选择器字段到表单字段的映射。 */
        fun of(field: RuleSelectorField): RuleField = when (field) {
            RuleSelectorField.MATCHES -> MATCHES
            RuleSelectorField.ANY_MATCHES -> ANY_MATCHES
            RuleSelectorField.EXCLUDE_MATCHES -> EXCLUDE_MATCHES
            RuleSelectorField.EXCLUDE_ALL_MATCHES -> EXCLUDE_ALL_MATCHES
        }
    }
}

/**
 * 规则组页与订阅页使用的共享字段标识。
 *
 * 规则校验器在组校验中会产出这些字段的问题，规则页不展示这些字段。
 *
 * @param key 字段标识
 * @author Joker.X
 */
enum class RuleEditorSharedField(override val key: String) : RuleEditorFieldKey {
    /** 重置匹配状态。 */
    RESET_MATCH("resetMatch"),

    /** 规则类别。 */
    CATEGORIES("categories"),
}
