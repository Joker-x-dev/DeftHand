package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope

/**
 * 规则编辑草稿模型。
 *
 * 编辑模式采用「每层一份局部草稿，确认即落盘」的提交方式，草稿只服务于表单绑定，
 * 与订阅正文模型职责不同，因此单独建模：
 *
 * - 数值与可继承参数统一用 [String] 承载，并在 [RuleGroupScope] 语义下区分「未填写」与「0」。
 *   直接用数值类型会出现在输入过程中清空或输入负号被吞掉的问题。
 * - 可继承字段允许为 null，表示「跟随规则组」。gkd 的解析链是 `规则级 ?: 规则组级 ?: 默认值`，
 *   因此规则级的 `fastQuery`、`matchTime`、`activityIds` 等字段必须保留「未声明」这一状态，
 *   否则编辑保存会把「跟随」固化成具体取值。
 * - 可空布尔同样保留「未声明」：规则级表示跟随，规则组级只是与 false 等价但能精确回写原始声明状态。
 *
 * 与订阅正文的双向转换集中在 `RuleDraftConverter`，草稿本身不感知序列化格式。
 *
 * @author Joker.X
 */

/**
 * 下标位置草稿。
 *
 * 六个字段都是数学表达式，页面提供百分比自动生成与手写表达式两种录入方式。
 *
 * @param left 距左边界表达式
 * @param top 距上边界表达式
 * @param right 距右边界表达式
 * @param bottom 距下边界表达式
 * @param x 绝对横坐标表达式
 * @param y 绝对纵坐标表达式
 * @author Joker.X
 */
data class PositionDraft(
    val left: String? = null,
    val top: String? = null,
    val right: String? = null,
    val bottom: String? = null,
    val x: String? = null,
    val y: String? = null,
) {
    /** 是否所有表达式都未填写。 */
    val isEmpty: Boolean
        get() = listOf(left, top, right, bottom, x, y).all { it.isNullOrBlank() }
}

/**
 * 滑动参数草稿。
 *
 * @param start 起点位置
 * @param end 终点位置
 * @param duration 滑动时长，单位毫秒
 * @author Joker.X
 */
data class SwipeDraft(
    val start: PositionDraft = PositionDraft(),
    val end: PositionDraft = PositionDraft(),
    val duration: String? = null,
)

/**
 * 整数匹配器草稿。
 *
 * @param minimum 最小值
 * @param maximum 最大值
 * @param include 必须包含的取值
 * @param exclude 必须排除的取值
 * @author Joker.X
 */
data class IntMatcherDraft(
    val minimum: String? = null,
    val maximum: String? = null,
    val include: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
)

/**
 * 字符串匹配器草稿。
 *
 * @param pattern 正则表达式
 * @param include 必须包含的取值
 * @param exclude 必须排除的取值
 * @author Joker.X
 */
data class StringMatcherDraft(
    val pattern: String? = null,
    val include: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
)

/**
 * 全局规则组或全局规则中的应用例外草稿。
 *
 * 规则组级使用 [enable] 控制该应用是否启用本组；规则级应用例外没有该语义，
 * 转换时按原值保留，页面在规则级不展示该开关。
 *
 * @param id 应用包名
 * @param enable 该应用下是否启用本规则组
 * @param activityIds 生效界面
 * @param excludeActivityIds 排除界面
 * @param versionCode 版本号匹配器
 * @param versionName 版本名匹配器
 * @author Joker.X
 */
data class GlobalAppDraft(
    val id: String = "",
    val enable: Boolean? = null,
    val activityIds: List<String>? = null,
    val excludeActivityIds: List<String>? = null,
    val versionCode: IntMatcherDraft? = null,
    val versionName: StringMatcherDraft? = null,
)

/**
 * 规则类别草稿。
 *
 * 类别只是「名称前缀 → 归类」的映射，规则组通过名称前缀归属类别。
 *
 * @param key 类别键，订阅内唯一
 * @param name 类别名称，同时作为规则组归类前缀
 * @param enable 类别启用状态
 * @param desc 类别说明
 * @author Joker.X
 */
data class CategoryDraft(
    val key: String? = null,
    val name: String = "",
    val enable: Boolean? = null,
    val desc: String? = null,
)

/**
 * 规则草稿。
 *
 * [scope] 决定哪些字段参与展示与写回；非本作用域字段保持原值以便无损回写。
 *
 * @param scope 所属规则组作用域
 * @param key 规则键，需要被同组规则的 `preKeys` 引用
 * @param name 规则名称
 * @param action 动作名称，见 `GkdAction`；为空表示未声明，页面按 [DEFAULT_ACTION] 展示
 * @param preKeys 需要先命中的规则键
 * @param matches 必须全部命中的选择器，多条按顺序链式执行
 * @param anyMatches 至少命中一个的选择器
 * @param excludeMatches 必须不命中的选择器
 * @param excludeAllMatches 全部不可命中的选择器
 * @param position 点击位置表达式
 * @param swipeArg 滑动参数
 * @param snapshotUrls 快照地址
 * @param excludeSnapshotUrls 排除的快照地址
 * @param exampleUrls 示例地址
 * @param resetMatch 匹配状态重置时机：activity / match / app
 * @param matchTime 匹配有效时长，单位毫秒
 * @param matchDelay 匹配延迟，单位毫秒
 * @param actionCd 执行冷却，单位毫秒
 * @param actionDelay 执行延迟，单位毫秒
 * @param actionMaximum 最大执行次数
 * @param actionMaximumKey 共享执行次数的规则键
 * @param actionCdKey 共享执行冷却的规则键
 * @param forcedTime 强制触发时长，单位毫秒
 * @param priorityTime 优先级时长，单位毫秒
 * @param priorityActionMaximum 优先级内最大执行次数
 * @param fastQuery 是否启用快速查询
 * @param matchRoot 是否从根节点开始匹配
 * @param order 执行顺序，数值越小越靠前
 * @param activityIds 生效界面，仅应用规则
 * @param excludeActivityIds 排除界面，仅应用规则
 * @param versionCode 版本号匹配器，仅应用规则
 * @param versionName 版本名匹配器，仅应用规则
 * @param matchAnyApp 是否匹配任意应用，仅全局规则
 * @param matchSystemApp 是否匹配系统应用，仅全局规则
 * @param matchLauncher 是否匹配桌面，仅全局规则
 * @param apps 规则级应用例外，仅全局规则
 * @author Joker.X
 */
data class RuleDraft(
    val scope: RuleGroupScope,
    val key: String? = null,
    val name: String? = null,
    val action: String? = null,
    val preKeys: List<String> = emptyList(),
    val matches: List<String> = emptyList(),
    val anyMatches: List<String> = emptyList(),
    val excludeMatches: List<String> = emptyList(),
    val excludeAllMatches: List<String> = emptyList(),
    val position: PositionDraft? = null,
    val swipeArg: SwipeDraft? = null,
    val snapshotUrls: List<String>? = null,
    val excludeSnapshotUrls: List<String>? = null,
    val exampleUrls: List<String>? = null,
    val resetMatch: String? = null,
    val matchTime: String? = null,
    val matchDelay: String? = null,
    val actionCd: String? = null,
    val actionDelay: String? = null,
    val actionMaximum: String? = null,
    val actionMaximumKey: String? = null,
    val actionCdKey: String? = null,
    val forcedTime: String? = null,
    val priorityTime: String? = null,
    val priorityActionMaximum: String? = null,
    val fastQuery: Boolean? = null,
    val matchRoot: Boolean? = null,
    val order: String? = null,
    val activityIds: List<String>? = null,
    val excludeActivityIds: List<String>? = null,
    val versionCode: IntMatcherDraft? = null,
    val versionName: StringMatcherDraft? = null,
    val matchAnyApp: Boolean? = null,
    val matchSystemApp: Boolean? = null,
    val matchLauncher: Boolean? = null,
    val apps: List<GlobalAppDraft>? = null,
) {
    companion object {
        /** 动作缺省值，与 gkd 未声明动作时的行为一致。 */
        const val DEFAULT_ACTION = "clickNode"
    }
}

/**
 * 规则组草稿。
 *
 * 规则组字段都是自身取值，不参与向上继承，因此数值同样用 [String] 承载只为了输入体验，
 * 可空布尔保留原始声明状态便于无损回写。
 *
 * @param scope 作用域：全局规则组或应用规则组
 * @param appId 所属应用包名，全局规则组为空
 * @param key 规则组键
 * @param name 规则组名称，建议以「类别-场景」命名
 * @param desc 规则组说明
 * @param enable 启用状态，未声明时页面按启用展示
 * @param order 执行顺序，数值越小越靠前
 * @param fastQuery 是否启用快速查询
 * @param matchRoot 是否从根节点开始匹配
 * @param resetMatch 匹配状态重置时机
 * @param actionCd 执行冷却，单位毫秒
 * @param actionCdKey 共享执行冷却的规则键
 * @param actionDelay 执行延迟，单位毫秒
 * @param actionMaximum 最大执行次数
 * @param actionMaximumKey 共享执行次数的规则键
 * @param forcedTime 强制触发时长，单位毫秒
 * @param priorityTime 优先级时长，单位毫秒
 * @param priorityActionMaximum 优先级内最大执行次数
 * @param matchTime 匹配有效时长，单位毫秒
 * @param matchDelay 匹配延迟，单位毫秒
 * @param activityIds 生效界面，仅应用规则组
 * @param excludeActivityIds 排除界面，仅应用规则组
 * @param versionCode 版本号匹配器，仅应用规则组
 * @param versionName 版本名匹配器，仅应用规则组
 * @param ignoreGlobalGroupMatch 是否忽略全局规则组匹配，仅应用规则组
 * @param disableIfAppGroupMatch 命中同名应用规则组时禁用本组，仅全局规则组
 * @param matchAnyApp 是否匹配任意应用，仅全局规则组
 * @param matchSystemApp 是否匹配系统应用，仅全局规则组
 * @param matchLauncher 是否匹配桌面，仅全局规则组
 * @param apps 规则组级应用配置，仅全局规则组
 * @param snapshotUrls 快照地址
 * @param excludeSnapshotUrls 排除的快照地址
 * @param exampleUrls 示例地址
 * @param rules 组内规则
 * @author Joker.X
 */
data class GroupDraft(
    val scope: RuleGroupScope,
    val appId: String? = null,
    val key: String? = null,
    val name: String = "",
    val desc: String? = null,
    val enable: Boolean? = null,
    val order: String? = null,
    val fastQuery: Boolean? = null,
    val matchRoot: Boolean? = null,
    val resetMatch: String? = null,
    val actionCd: String? = null,
    val actionCdKey: String? = null,
    val actionDelay: String? = null,
    val actionMaximum: String? = null,
    val actionMaximumKey: String? = null,
    val forcedTime: String? = null,
    val priorityTime: String? = null,
    val priorityActionMaximum: String? = null,
    val matchTime: String? = null,
    val matchDelay: String? = null,
    val activityIds: List<String>? = null,
    val excludeActivityIds: List<String>? = null,
    val versionCode: IntMatcherDraft? = null,
    val versionName: StringMatcherDraft? = null,
    val ignoreGlobalGroupMatch: Boolean? = null,
    val disableIfAppGroupMatch: String? = null,
    val matchAnyApp: Boolean? = null,
    val matchSystemApp: Boolean? = null,
    val matchLauncher: Boolean? = null,
    val apps: List<GlobalAppDraft>? = null,
    val snapshotUrls: List<String>? = null,
    val excludeSnapshotUrls: List<String>? = null,
    val exampleUrls: List<String>? = null,
    val rules: List<RuleDraft> = emptyList(),
) {
    /** 组内规则是否都未填写选择器。 */
    val hasEmptyRule: Boolean
        get() = rules.any { rule ->
            rule.matches.isEmpty() && rule.anyMatches.isEmpty() && rule.excludeMatches.isEmpty()
        }
}

/**
 * 订阅元信息与规则类别草稿。
 *
 * 只承担编辑模式主页的订阅信息与类别编排；全局规则组与应用规则组按层级单独编辑，
 * 因此这里不持有整份正文，避免页面长时间持有一份可能与磁盘不同步的全量快照。
 *
 * @param id 订阅 ID，为空表示新建
 * @param name 订阅名称
 * @param version 订阅版本号
 * @param author 订阅作者
 * @param updateUrl 订阅文件来源地址
 * @param supportUri 订阅反馈地址
 * @param checkUpdateUrl 版本检查地址
 * @param categories 规则类别
 * @author Joker.X
 */
data class SubscriptionDraft(
    val id: Long? = null,
    val name: String = "",
    val version: String? = null,
    val author: String? = null,
    val updateUrl: String? = null,
    val supportUri: String? = null,
    val checkUpdateUrl: String? = null,
    val categories: List<CategoryDraft> = emptyList(),
)
