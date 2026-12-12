package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft

/**
 * 编辑模式主页中的规则组条目。
 *
 * [enable] 是订阅正文里规则组自带的启用标记，与「按应用禁用/跟随默认」这类用户配置无关；
 * 编辑模式改写的是正文，用户配置仍由详情页维护。
 *
 * @param scope 作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param groupKey 规则组键
 * @param name 规则组名称
 * @param desc 规则组说明
 * @param ruleCount 规则条数
 * @param enable 订阅正文中的启用标记
 * @param valid 组内选择器是否全部合法
 * @author Joker.X
 */
data class RuleEditorGroupRow(
    val scope: RuleGroupScope,
    val appId: String?,
    val groupKey: Int,
    val name: String,
    val desc: String?,
    val ruleCount: Int,
    val valid: Boolean,
)

/**
 * 编辑模式主页中的应用条目。
 *
 * @param appId 应用包名
 * @param appName 应用名称，未安装时为空
 * @param groups 该应用的规则组
 * @author Joker.X
 */
data class RuleEditorAppRow(
    val appId: String,
    val appName: String?,
    val groups: List<RuleEditorGroupRow>,
)

/**
 * 编辑模式主页中的规则类别条目。
 *
 * @param key 类别键
 * @param name 类别名称
 * @param desc 类别说明
 * @param enable 订阅正文中的类别启用标记
 * @param groupCount 归入该类别的规则组数量
 * @param appCount 归入该类别的应用数量
 * @author Joker.X
 */
data class RuleEditorCategoryRow(
    val key: Int,
    val name: String,
    val desc: String?,
    val groupCount: Int,
    val appCount: Int,
)

/**
 * 已安装应用条目。
 *
 * @param appId 应用包名
 * @param name 应用名称，取不到时返回包名
 * @author Joker.X
 */
data class InstalledAppRow(
    val appId: String,
    val name: String,
)

/**
 * 编辑模式主页状态。
 *
 * 草稿与规则组列表来自不同数据源：草稿只在进入页面时读取一次，避免用户在输入元信息时被外部写入覆盖；
 * 规则组列表订阅订阅索引，从规则组编辑页返回后自动刷新。
 *
 * @param loaded 订阅正文是否已加载完成
 * @param isNew 是否为尚未持久化的新建订阅
 * @param isRemote 是否为远程订阅，远程订阅的改动可能被后续更新覆盖
 * @param draft 订阅信息与规则类别草稿
 * @param validation 草稿校验结果
 * @param remoteNoticeShown 远程订阅提示是否已展示，避免重复打扰
 * @param globalGroups 全局规则组
 * @param apps 应用与其规则组
 * @param categories 规则类别
 * @param groupCount 已保存的规则组总数，用于规模统计
 * @param ruleCount 已保存的规则总数，用于规模统计
 * @param installedApps 设备上已安装的应用，按名称排序，供应用选择弹层使用
 * @author Joker.X
 */
data class RuleEditorUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = false,
    val isRemote: Boolean = false,
    val draft: SubscriptionDraft = SubscriptionDraft(),
    val validation: RuleEditorValidation = RuleEditorValidation(),
    val remoteNoticeShown: Boolean = false,
    val globalGroups: List<RuleEditorGroupRow> = emptyList(),
    val apps: List<RuleEditorAppRow> = emptyList(),
    val categories: List<RuleEditorCategoryRow> = emptyList(),
    val groupCount: Int = 0,
    val ruleCount: Int = 0,
    val installedApps: List<InstalledAppRow> = emptyList(),
) {
    /** 是否存在阻断保存的校验问题。 */
    val hasBlockingIssue: Boolean
        get() = validation.hasBlockingIssue

    /** 阻断类问题数量，用于底部提示。 */
    val blockingIssueCount: Int
        get() = validation.issues.count { it.isBlocking }

    /** 提示类问题数量，用于底部提示。 */
    val warningCount: Int
        get() = validation.issues.count { !it.isBlocking }

}
