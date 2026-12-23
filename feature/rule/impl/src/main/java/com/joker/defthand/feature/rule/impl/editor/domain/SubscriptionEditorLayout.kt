package com.joker.defthand.feature.rule.impl.editor.domain

/**
 * 订阅编辑页聚焦定位目标。
 *
 * 保存失败或进入下级页前校验失败时，页面先切换到 [tab]，再滚动到该标签页列表中的 [itemIndex]。
 *
 * @param tab 目标字段所在标签页
 * @param itemIndex 目标条目在标签页懒加载列表中的下标（不含页面边缘留白项）
 * @param itemKey 目标条目的稳定键
 * @author Joker.X
 */
data class SubscriptionEditorFocusTarget(
    val tab: RuleEditorTab,
    val itemIndex: Int,
    val itemKey: String,
)

/**
 * 订阅编辑页字段定位与列表条目键规则。
 *
 * 所有标签页的条目下标均按页面展示顺序固定声明，避免在校验结果与列表之间重复手算偏移。
 *
 * @author Joker.X
 */
object SubscriptionEditorLayout {

    /** 信息页条目键：统计卡片。 */
    const val INFO_SCALE_KEY = "editor-info-scale"

    /** 信息页条目键：订阅名称输入。 */
    const val INFO_NAME_KEY = "editor-info-name"

    /** 信息页条目键：版本号输入。 */
    const val INFO_VERSION_KEY = "editor-info-version"

    /** 信息页条目键：只读信息卡片。 */
    const val INFO_READONLY_KEY = "editor-info-readonly"

    /** 类别页条目键：字段校验反馈。 */
    const val CATEGORY_FEEDBACK_KEY = "editor-category-feedback"

    /** 类别页条目键：空状态提示。 */
    const val CATEGORY_EMPTY_KEY = "editor-category-empty"

    /** 类别页条目键：添加类别按钮。 */
    const val CATEGORY_ADD_KEY = "editor-category-add"

    /** 全局页条目键：空状态提示。 */
    const val GLOBAL_EMPTY_KEY = "editor-global-empty"

    /** 全局页定位键：列表起始位置。 */
    const val GLOBAL_LIST_KEY = "editor-global-list"

    /** 全局页条目键：添加全局规则组按钮。 */
    const val GLOBAL_ADD_KEY = "editor-global-add"

    /** 应用页条目键：空状态提示。 */
    const val APP_EMPTY_KEY = "editor-app-empty"

    /** 应用页定位键：列表起始位置。 */
    const val APP_LIST_KEY = "editor-app-list"

    /** 应用页条目键：添加应用按钮。 */
    const val APP_ADD_KEY = "editor-app-add"

    /**
     * 按页面字段顺序返回首个存在错误的字段。
     *
     * @param errors 字段到错误信息的映射
     * @return 首个错误字段，无错误时返回 null
     * @author Joker.X
     */
    fun firstErrorField(errors: Map<SubscriptionEditorField, String>): SubscriptionEditorField? =
        SubscriptionEditorField.entries.firstOrNull { it in errors }

    /**
     * 返回字段对应的标签页与条目定位目标。
     *
     * @param field 订阅编辑字段
     * @return 聚焦定位目标
     * @author Joker.X
     */
    fun focusTarget(field: SubscriptionEditorField): SubscriptionEditorFocusTarget = when (field) {
        SubscriptionEditorField.NAME -> SubscriptionEditorFocusTarget(RuleEditorTab.Info, 1, INFO_NAME_KEY)
        SubscriptionEditorField.VERSION -> SubscriptionEditorFocusTarget(RuleEditorTab.Info, 2, INFO_VERSION_KEY)
        SubscriptionEditorField.CATEGORIES -> SubscriptionEditorFocusTarget(RuleEditorTab.Category, 0, CATEGORY_FEEDBACK_KEY)
        SubscriptionEditorField.GLOBAL_GROUPS -> SubscriptionEditorFocusTarget(RuleEditorTab.Global, 0, GLOBAL_LIST_KEY)
        SubscriptionEditorField.APPS -> SubscriptionEditorFocusTarget(RuleEditorTab.App, 0, APP_LIST_KEY)
    }

    /**
     * 生成类别条目稳定键，包含下标以容忍重复或缺失的类别键。
     *
     * @param index 类别在列表中的下标
     * @param key 类别键，缺失时为 -1
     * @return 列表条目键
     * @author Joker.X
     */
    fun categoryKey(index: Int, key: Int): String = "editor-category-$key-$index"

    /**
     * 生成规则组条目稳定键，包含作用域、应用与下标以容忍重复的规则组键。
     *
     * @param index 规则组在所属列表中的下标
     * @param scope 规则组作用域
     * @param appId 所属应用包名，全局规则组为 null
     * @param groupKey 规则组键
     * @return 列表条目键
     * @author Joker.X
     */
    fun groupKey(index: Int, scope: String, appId: String?, groupKey: Int): String =
        "editor-group-$scope-${appId.orEmpty()}-$groupKey-$index"

    /**
     * 生成应用条目稳定键，包含下标以容忍重复的应用包名。
     *
     * @param index 应用在列表中的下标
     * @param appId 应用包名
     * @return 列表条目键
     * @author Joker.X
     */
    fun appKey(index: Int, appId: String): String = "editor-app-$appId-$index"
}
