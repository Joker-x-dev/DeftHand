package com.joker.defthand.feature.rule.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 规则功能域路由。
 *
 * @author Joker.X
 */
object RuleRoutes {

    /**
     * 规则组作用域。
     *
     * 应用规则组的键只在**所属应用内**唯一，全局规则组另属一套命名空间；
     * 规则组与规则的编辑路由都必须显式携带作用域，否则无法确定目标节点。
     *
     * @author Joker.X
     */
    @Serializable
    enum class RuleGroupScope {
        /** 全局规则组。 */
        Global,

        /** 应用规则组。 */
        App,
    }

    /** 应用白名单页面。 */
    @Serializable
    data object RuleWhiteList : NavKey

    /** 订阅列表页面。 */
    @Serializable
    data object RuleSubs : NavKey

    /**
     * 订阅详情页面。
     *
     * 同一页面承载订阅查看、编辑与新建三种形态：传入 [subscriptionId] 为查看/编辑，
     * 不传则为新建。
     *
     * @param subscriptionId 订阅 ID，为空表示新建订阅
     * @author Joker.X
     */
    @Serializable
    data class RuleSubsDetail(
        val subscriptionId: Long? = null,
    ) : NavKey

    /**
     * 规则编辑模式主页。
     *
     * 编辑模式与详情模式完全分离：详情页只负责查看与启用，本页负责改写订阅正文。
     * 页面按订阅信息、规则类别、全局规则组、应用规则组四个标签组织，
     * 规则组与规则继续进入各自的编辑页，避免把所有字段堆在同一页面里。
     *
     * @param subscriptionId 订阅 ID，为空表示新建订阅
     * @author Joker.X
     */
    @Serializable
    data class RuleEditor(
        val subscriptionId: Long? = null,
    ) : NavKey

    /**
     * 应用编辑页面。
     *
     * 编辑模式下应用是规则组的上一层容器：订阅 → 应用 → 规则组 → 规则，
     * 与订阅正文 `apps[].groups[].rules[]` 的结构一致。
     *
     * @param subscriptionId 订阅 ID
     * @param appId 应用包名
     * @author Joker.X
     */
    @Serializable
    data class RuleEditorApp(
        val subscriptionId: Long? = null,
        val appId: String,
    ) : NavKey

    /**
     * 规则组编辑页面。
     *
     * @param subscriptionId 订阅 ID
     * @param scope 规则组作用域；应用规则组的键仅在所属应用内唯一
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 规则组键，为空表示新建
     * @author Joker.X
     */
    @Serializable
    data class RuleEditorGroup(
        val subscriptionId: Long,
        val scope: RuleGroupScope,
        val appId: String? = null,
        val groupKey: Int? = null,
    ) : NavKey

    /**
     * 规则编辑页面。
     *
     * 规则允许没有 `key`（gkd 订阅中大量规则如此），因此定位用**组内下标**而不是规则键；
     * 规则键只用于展示与前置键校验。
     *
     * @param subscriptionId 订阅 ID
     * @param scope 规则组作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 规则在组内的下标，为空表示新建
     * @author Joker.X
     */
    @Serializable
    data class RuleEditorRule(
        val subscriptionId: Long,
        val scope: RuleGroupScope,
        val appId: String? = null,
        val groupKey: Int,
        val ruleIndex: Int? = null,
    ) : NavKey

    /**
     * 界面日志页面。
     *
     * 展示顶层界面切换记录，用于排查规则为何未命中。
     *
     * @author Joker.X
     */
    @Serializable
    data object RuleActivityLogs : NavKey

    /**
     * 无障碍事件日志页面。
     *
     * 展示无障碍服务收到的原始事件，用于排查规则为何没有命中。
     *
     * @author Joker.X
     */
    @Serializable
    data object RuleA11yEventLogs : NavKey

    /** 局部无障碍白名单页面。
     *
     * 白名单内的应用在自动化模式下改用无障碍执行，用于兼容 UiAutomation 无法操作的应用。
     *
     * @author Joker.X
     */
    @Serializable
    data object RuleScopeApps : NavKey

    /**
     * 屏蔽无障碍列表页面。
     *
     * 列表中的应用在「局部关闭」生效时暂停规则匹配与节点读取，无障碍服务保持连接。
     *
     * @author Joker.X
     */
    @Serializable
    data object RuleBlockA11yApps : NavKey

    /**
     * 应用列表页面。
     *
     * 汇总所有启用订阅中出现规则的应用，跨订阅聚合同一个应用的规则规模与启用状态。
     *
     * @author Joker.X
     */
    @Serializable
    data object RuleApps : NavKey

    /**
     * 应用规则组配置页面。
     *
     * 聚合全部启用订阅中该应用的规则组与适用于该应用的全局规则组，
     * 与 gkd 应用页点击后进入的应用配置页一致。
     *
     * @param appId 应用包名
     * @param focusSubsId 需要聚焦定位的订阅 ID，为空表示不定位
     * @param focusGroupKey 需要聚焦定位的规则组键
     * @param focusGlobal 聚焦的规则组是否为全局规则组
     * @author Joker.X
     */
    @Serializable
    data class RuleAppConfig(
        val appId: String,
        val focusSubsId: Long? = null,
        val focusGroupKey: Int? = null,
        val focusGlobal: Boolean = false,
    ) : NavKey

    /**
     * 规则组列表页面。
     *
     * 承载三种进入方式：指定 [categoryKey] 查看该类别下的规则组（按应用分组展示）、
     * 指定 [appId] 查看该应用的规则组、两者都为空时查看全局规则组。
     *
     * @param subscriptionId 订阅 ID
     * @param categoryKey 规则类别键
     * @param appId 应用包名
     * @author Joker.X
     */
    @Serializable
    data class RuleGroups(
        val subscriptionId: Long,
        val categoryKey: Int? = null,
        val appId: String? = null,
    ) : NavKey

    /**
     * 规则组详情页面。
     *
     * 应用规则组的键只在**所属应用内**唯一，不同应用可以取相同值；全局规则组另属一套命名空间。
     * 因此已知归属时必须同时传 [appId] 与 [global]，仅按 key 扫描会打开其他应用的同键规则组。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param appId 所属应用包名，全局规则组为空
     * @param global 是否为全局规则组，为空时按回退顺序解析
     * @author Joker.X
     */
    @Serializable
    data class RuleGroupDetail(
        val subscriptionId: Long,
        val groupKey: Int,
        val appId: String? = null,
        val global: Boolean? = null,
    ) : NavKey

    /**
     * 规则组排除配置页面。
     *
     * 规则组键在订阅内唯一，应用规则组与全局规则组由页面自行判定。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param appId 所属应用包名，全局规则组为空；应用规则组的键仅在应用内唯一，必须显式指定
     * @author Joker.X
     */
    @Serializable
    data class RuleGroupExclude(
        val subscriptionId: Long,
        val groupKey: Int,
        val appId: String? = null,
    ) : NavKey

    /** 触发记录页面。 */
    @Serializable
    data object RuleTriggers : NavKey

    /** 规则设置页面。 */
    @Serializable
    data object RuleSettings : NavKey

    /** 按应用禁用页面。 */
    @Serializable
    data object RuleDisableApps : NavKey

    /** 按页面禁用页面。 */
    @Serializable
    data object RuleDisablePages : NavKey

    /** 快照审查页面。 */
    @Serializable
    data object RuleSnapshot : NavKey

    /** 快照设置页面。 */
    @Serializable
    data object RuleSnapshotSettings : NavKey

    /**
     * 快照详情页面。
     *
     * @param snapshotId 快照主键
     * @author Joker.X
     */
    @Serializable
    data class RuleSnapshotDetail(
        val snapshotId: Long,
    ) : NavKey

    /** 节点检查页面。 */
    @Serializable
    data object NodeInspector : NavKey
}
