package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope

/**
 * 规则组列表条目。
 *
 * @param scope 规则组作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param groupKey 规则组键
 * @param name 规则组名称
 * @param desc 规则组说明
 * @param ruleCount 规则条数
 * @param valid 选择器是否合法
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
 * 应用列表条目。
 *
 * @param appId 应用包名
 * @param appName 应用名称，未安装或未知时为空
 * @param groups 应用下的规则组
 * @author Joker.X
 */
data class RuleEditorAppRow(
    val appId: String,
    val appName: String?,
    val groups: List<RuleEditorGroupRow>,
)

/**
 * 规则类别列表条目。
 *
 * @param key 类别键
 * @param name 类别名称
 * @param desc 类别说明
 * @param groupCount 关联的规则组数量
 * @param appCount 关联的应用数量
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
 * @param name 应用名称
 * @author Joker.X
 */
data class InstalledAppRow(
    val appId: String,
    val name: String,
)

/**
 * 订阅编辑页界面状态。
 *
 * 仅描述页面所处阶段与只读派生数据；草稿、校验错误、保存锁与确认状态由表单控制器管理。
 *
 * @author Joker.X
 */
sealed interface RuleEditorUiState {
    /** 正在加载订阅。 */
    data object Loading : RuleEditorUiState

    /** 目标订阅不存在或加载失败。 */
    data object NotFound : RuleEditorUiState

    /**
     * 订阅已加载，可以编辑。
     *
     * @param isNew 是否为尚未落库的新订阅
     * @param isRemote 是否来自远程订阅源
     * @param remoteNoticeShown 是否已展示远程订阅提示
     * @param globalGroups 全局规则组列表
     * @param apps 应用列表
     * @param categories 类别列表
     * @param groupCount 规则组总数
     * @param ruleCount 规则总数
     * @param installedApps 已安装应用列表
     */
    data class Ready(
        val isNew: Boolean,
        val isRemote: Boolean,
        val remoteNoticeShown: Boolean,
        val globalGroups: List<RuleEditorGroupRow>,
        val apps: List<RuleEditorAppRow>,
        val categories: List<RuleEditorCategoryRow>,
        val groupCount: Int,
        val ruleCount: Int,
        val installedApps: List<InstalledAppRow>,
    ) : RuleEditorUiState
}