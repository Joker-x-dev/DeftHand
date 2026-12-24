package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorDraft
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupMeta
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleMeta
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅编辑页预览数据。
 *
 * 页面状态与草稿成对提供，覆盖「已有订阅」「新建订阅」「空订阅」三种形态。
 *
 * @param uiState 页面阶段与派生数据
 * @param draft 订阅编辑草稿
 * @param globalGroups 全局规则组列表
 * @param apps 应用列表
 * @param categories 类别列表
 * @param installedApps 本机已安装应用列表
 * @author Joker.X
 */
data class RuleEditorPreviewState(
    val uiState: RuleEditorUiState,
    val draft: SubscriptionEditorDraft,
    val globalGroups: List<RuleEditorGroupRow> = emptyList(),
    val apps: List<RuleEditorAppRow> = emptyList(),
    val categories: List<RuleEditorCategoryRow> = emptyList(),
    val installedApps: List<InstalledAppRow> = emptyList(),
)

/**
 * 订阅编辑页预览数据提供器。
 *
 * @author Joker.X
 */
class RuleEditorPreviewStateProvider : PreviewParameterProvider<RuleEditorPreviewState> {
    override val values: Sequence<RuleEditorPreviewState> = sequenceOf(
        loadedState(),
        newSubscriptionState(),
        emptyState(),
    )
}

/**
 * 构造已有订阅的预览状态。
 *
 * @return 页面状态与草稿
 * @author Joker.X
 */
private fun loadedState(): RuleEditorPreviewState {
    val info = SubscriptionDraft(
        id = 9,
        name = "Mrlc的战神—天下无敌",
        version = "152",
        author = "Mrlc",
        supportUri = "https://tool.gljlw.com/qq/?qq=1757089",
        checkUpdateUrl = "./gkd.version.json5",
        updateUrl = "./gkd.version.json5",
        categories = listOf(
            CategoryDraft(key = "0", name = "开屏广告"),
            CategoryDraft(key = "1", name = "青少年模式"),
            CategoryDraft(key = "6", name = "局部广告", desc = "浮窗类"),
        ),
    )
    val draft = SubscriptionEditorDraft(
        info = info,
        globalGroups = listOf(
            RawSubscription.RawGlobalGroup(
                key = 0,
                name = "开屏广告-全局关闭应用的开屏广告",
                desc = "关闭应用的开屏广告",
            ),
            RawSubscription.RawGlobalGroup(
                key = 1,
                name = "更新提示-全局关闭应用的更新弹窗",
            ),
        ),
        apps = listOf(
            RawSubscription.RawApp(
                id = "tv.danmaku.bili",
                name = "哔哩哔哩",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = 10,
                        name = "分段广告-首页推荐视频卡片广告",
                        desc = "点击右上角关闭",
                    ),
                ),
            ),
            RawSubscription.RawApp(
                id = "com.baidu.input",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = 2,
                        name = "局部广告-底部会员悬浮卡片",
                    ),
                ),
            ),
        ),
    )
    return RuleEditorPreviewState(
        uiState = RuleEditorUiState.Ready(
            isNew = false,
            isRemote = true,
            remoteNoticeShown = false,
            groupCount = 4,
            ruleCount = 7,
        ),
        draft = draft,
        globalGroups = listOf(
            RuleEditorGroupRow(
                scope = RuleGroupScope.Global,
                appId = null,
                groupKey = 0,
                name = "开屏广告-全局关闭应用的开屏广告",
                desc = "关闭应用的开屏广告",
                ruleCount = 1,
                valid = true,
            ),
            RuleEditorGroupRow(
                scope = RuleGroupScope.Global,
                appId = null,
                groupKey = 1,
                name = "更新提示-全局关闭应用的更新弹窗",
                desc = null,
                ruleCount = 2,
                valid = true,
            ),
        ),
        apps = listOf(
            RuleEditorAppRow(
                appId = "tv.danmaku.bili",
                appName = "哔哩哔哩",
                groups = listOf(
                    RuleEditorGroupRow(
                        scope = RuleGroupScope.App,
                        appId = "tv.danmaku.bili",
                        groupKey = 10,
                        name = "分段广告-首页推荐视频卡片广告",
                        desc = "点击右上角关闭",
                        ruleCount = 2,
                        valid = true,
                    ),
                ),
            ),
            RuleEditorAppRow(
                appId = "com.baidu.input",
                appName = null,
                groups = listOf(
                    RuleEditorGroupRow(
                        scope = RuleGroupScope.App,
                        appId = "com.baidu.input",
                        groupKey = 2,
                        name = "局部广告-底部会员悬浮卡片",
                        desc = null,
                        ruleCount = 2,
                        valid = true,
                    ),
                ),
            ),
        ),
        categories = listOf(
            RuleEditorCategoryRow(key = 0, name = "开屏广告", desc = null, groupCount = 12, appCount = 9),
            RuleEditorCategoryRow(key = 1, name = "青少年模式", desc = null, groupCount = 3, appCount = 2),
            RuleEditorCategoryRow(key = 6, name = "局部广告", desc = "浮窗类", groupCount = 21, appCount = 14),
        ),
        installedApps = listOf(
            InstalledAppRow(appId = "tv.danmaku.bili", name = "哔哩哔哩"),
            InstalledAppRow(appId = "com.baidu.input", name = "百度输入法"),
            InstalledAppRow(appId = "li.songe.gkd", name = "GKD"),
        ),
    )
}

/**
 * 构造新建订阅的预览状态。
 *
 * @return 页面状态与草稿
 * @author Joker.X
 */
private fun newSubscriptionState(): RuleEditorPreviewState = RuleEditorPreviewState(
    uiState = RuleEditorUiState.Ready(
        isNew = true,
        isRemote = false,
        remoteNoticeShown = false,
        groupCount = 0,
        ruleCount = 0,
    ),
    draft = SubscriptionEditorDraft(info = SubscriptionDraft(version = "1")),
)

/**
 * 构造空订阅的预览状态。
 *
 * @return 页面状态与草稿
 * @author Joker.X
 */
private fun emptyState(): RuleEditorPreviewState = RuleEditorPreviewState(
    uiState = RuleEditorUiState.Ready(
        isNew = false,
        isRemote = false,
        remoteNoticeShown = false,
        groupCount = 0,
        ruleCount = 0,
    ),
    draft = SubscriptionEditorDraft(
        info = SubscriptionDraft(id = -1, name = "空订阅", version = "1"),
    ),
)
/**
 * 规则组编辑页预览状态。
 *
 * 预览只提供静态表单数据，不依赖 ViewModel 与仓库。
 *
 * @param uiState 页面阶段
 * @param meta 规则组元信息
 * @param draft 规则组草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param rules 组内规则列表条目
 * @author Joker.X
 */
data class RuleEditorGroupPreviewState(
    val uiState: RuleEditorGroupUiState = RuleEditorGroupUiState.Ready,
    val meta: RuleEditorGroupMeta,
    val draft: GroupDraft,
    val errors: Map<GroupField, String> = emptyMap(),
    val warnings: Map<GroupField, String> = emptyMap(),
    val rules: List<RuleEditorRuleRow> = emptyList(),
)

/**
 * 规则组编辑页预览数据提供者。
 *
 * 覆盖全局规则组与应用规则组两种字段形态，用于检查作用域字段过滤与高级参数折叠前的布局。
 *
 * @author Joker.X
 */
class RuleEditorGroupPreviewStateProvider : PreviewParameterProvider<RuleEditorGroupPreviewState> {
    override val values: Sequence<RuleEditorGroupPreviewState> = sequenceOf(
        appGroupState(),
        globalGroupState(),
        emptyGroupState(),
        errorGroupState(),
    )
}

/**
 * 构造应用规则组预览状态。
 *
 * @return 预览状态
 * @author Joker.X
 */
private fun appGroupState(): RuleEditorGroupPreviewState = RuleEditorGroupPreviewState(
    meta = RuleEditorGroupMeta(
        isNew = false,
        scope = RuleGroupScope.App,
        appId = "tv.danmaku.bili",
        appName = "哔哩哔哩",
        originalKey = 10,
        installedApps = listOf(
            InstalledAppRow(appId = "tv.danmaku.bili", name = "哔哩哔哩"),
            InstalledAppRow(appId = "com.baidu.input", name = "百度输入法"),
        ),
    ),
    draft = GroupDraft(
        scope = RuleGroupScope.App,
        appId = "tv.danmaku.bili",
        key = "10",
        name = "分段广告-首页推荐视频卡片广告",
        desc = "点击右上角关闭",
        fastQuery = true,
        actionMaximum = "1",
        matchTime = "10000",
        activityIds = listOf("tv.danmaku.bili.MainActivityV2"),
        versionCode = IntMatcherDraft(minimum = "7000000"),
        snapshotUrls = listOf("https://i.gkd.li/i/14083540"),
    ),
    rules = listOf(
        RuleEditorRuleRow(
            index = 0,
            ruleKey = 0,
            name = null,
            action = "clickNode",
            selectorPreview = "@[vid=\"more\"] <<n [vid=\"tool_container\"]",
            valid = true,
        ),
        RuleEditorRuleRow(
            index = 1,
            ruleKey = 50,
            name = "点击[不感兴趣]",
            action = "clickNode",
            selectorPreview = "@[clickable=true] > [text=\"相似内容过多\"]",
            valid = false,
            problemResId = RuleRes.string.rule_editor_rule_selector_invalid,
        ),
    ),
)

/**
 * 构造全局规则组预览状态。
 *
 * @return 预览状态
 * @author Joker.X
 */
private fun globalGroupState(): RuleEditorGroupPreviewState = RuleEditorGroupPreviewState(
    meta = RuleEditorGroupMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
        installedApps = listOf(
            InstalledAppRow(appId = "li.songe.gkd", name = "GKD"),
            InstalledAppRow(appId = "com.tencent.wetype", name = "微信输入法"),
            InstalledAppRow(appId = "com.tmri.app.main", name = "交管12123"),
        ),
    ),
    draft = GroupDraft(
        scope = RuleGroupScope.Global,
        key = "2",
        name = "",
        disableIfAppGroupMatch = "开屏广告",
        matchAnyApp = true,
        apps = listOf(
            GlobalAppDraft(id = "li.songe.gkd"),
            GlobalAppDraft(id = "com.tencent.wetype"),
            GlobalAppDraft(id = "com.tmri.app.main"),
        ),
    ),
)

/**
 * 构造空规则组预览状态，覆盖全局规则组空规则与空应用例外布局。
 *
 * @return 预览状态
 * @author Joker.X
 */
private fun emptyGroupState(): RuleEditorGroupPreviewState = RuleEditorGroupPreviewState(
    meta = RuleEditorGroupMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
    ),
    draft = GroupDraft(
        scope = RuleGroupScope.Global,
        key = "3",
        name = "",
        apps = emptyList(),
    ),
)

/**
 * 构造规则组错误态预览状态，覆盖名称、规则列表与应用例外字段错误展示。
 *
 * @return 预览状态
 * @author Joker.X
 */
private fun errorGroupState(): RuleEditorGroupPreviewState = RuleEditorGroupPreviewState(
    meta = RuleEditorGroupMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
        installedApps = listOf(InstalledAppRow(appId = "li.songe.gkd", name = "GKD")),
    ),
    draft = GroupDraft(
        scope = RuleGroupScope.Global,
        key = "4",
        name = "",
        apps = listOf(GlobalAppDraft(id = "com.example.app")),
    ),
    errors = mapOf(
        GroupField.NAME to "规则组名称不能为空",
        GroupField.APPS to "应用包名不存在",
        GroupField.RULES to "规则列表包含无效规则",
    ),
)

/**
 * 规则编辑页预览数据。
 *
 * 覆盖应用规则与全局规则两种字段形态，用于检查作用域字段过滤、继承说明与折叠前的布局。
 *
 * @author Joker.X
 */
data class RuleEditorRulePreviewState(
    val meta: RuleEditorRuleMeta,
    val draft: RuleDraft,
    val validation: RuleEditorValidation = RuleEditorValidation(),
    val errors: Map<RuleField, String> = emptyMap(),
    val warnings: Map<RuleField, String> = emptyMap(),
)

/**
 * 规则编辑页预览数据提供者。
 *
 * @author Joker.X
 */
class RuleEditorRulePreviewStateProvider : PreviewParameterProvider<RuleEditorRulePreviewState> {
    override val values: Sequence<RuleEditorRulePreviewState> = sequenceOf(
        appRuleState(),
        globalRuleState(),
        emptyRuleState(),
        errorRuleState(),
    )
}

/**
 * 构造应用规则预览状态。
 *
 * @return 页面状态
 * @author Joker.X
 */
private fun appRuleState(): RuleEditorRulePreviewState = RuleEditorRulePreviewState(
    meta = RuleEditorRuleMeta(
        isNew = false,
        scope = RuleGroupScope.App,
        appId = "tv.danmaku.bili",
        groupKey = 10,
        groupName = "分段广告-首页推荐视频卡片广告",
        originalKey = 50,
        group = GroupDraft(scope = RuleGroupScope.App, key = "10", name = "分段广告-首页推荐视频卡片广告", matchTime = "10000"),
        availablePreKeys = listOf(0),
    ),
    draft = RuleDraft(
        scope = RuleGroupScope.App,
        key = "50",
        name = "点击[不感兴趣]",
        action = "clickNode",
        matches = listOf("@[clickable=true] > [text=\"相似内容过多\" || text=\"不感兴趣\"]"),
        anyMatches = listOf("[text=\"不感兴趣\"]"),
        preKeys = listOf("0"),
        actionCd = "3000",
        position = PositionDraft(left = "width * 0.9000", top = "height * 0.1000"),
        snapshotUrls = listOf("https://i.gkd.li/i/13625309"),
    ),
)

/**
 * 构造全局规则预览状态。
 *
 * @return 页面状态
 * @author Joker.X
 */
private fun globalRuleState(): RuleEditorRulePreviewState = RuleEditorRulePreviewState(
    meta = RuleEditorRuleMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
        groupKey = 1,
        groupName = "更新提示-全局关闭应用的更新弹窗",
        group = GroupDraft(scope = RuleGroupScope.Global, key = "1", name = "更新提示-全局关闭应用的更新弹窗"),
    ),
    draft = RuleDraft(
        scope = RuleGroupScope.Global,
        key = "0",
        matches = listOf("[text*=\"更新\"][visibleToUser=true]"),
    ),
)

/**
 * 构造空规则预览状态，覆盖选择器分组空态与应用例外空态。
 *
 * @return 页面状态
 * @author Joker.X
 */
private fun emptyRuleState(): RuleEditorRulePreviewState = RuleEditorRulePreviewState(
    meta = RuleEditorRuleMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
        groupKey = 1,
        groupName = "更新提示-全局关闭应用的更新弹窗",
        group = GroupDraft(scope = RuleGroupScope.Global, key = "1", name = "更新提示-全局关闭应用的更新弹窗"),
    ),
    draft = RuleDraft(
        scope = RuleGroupScope.Global,
        key = "0",
        apps = emptyList(),
    ),
)

/**
 * 构造规则错误态预览状态，覆盖选择器与应用例外字段错误展示。
 *
 * @return 页面状态
 * @author Joker.X
 */
private fun errorRuleState(): RuleEditorRulePreviewState = RuleEditorRulePreviewState(
    meta = RuleEditorRuleMeta(
        isNew = true,
        scope = RuleGroupScope.Global,
        groupKey = 1,
        groupName = "更新提示-全局关闭应用的更新弹窗",
        group = GroupDraft(scope = RuleGroupScope.Global, key = "1", name = "更新提示-全局关闭应用的更新弹窗"),
    ),
    draft = RuleDraft(
        scope = RuleGroupScope.Global,
        key = "0",
        matches = listOf("["),
        apps = listOf(GlobalAppDraft(id = "com.example.app")),
    ),
    errors = mapOf(
        RuleField.MATCHES to "选择器格式错误：缺少属性值",
        RuleField.APPS to "应用包名不存在",
    ),
)

/**
 * 应用编辑页预览状态。
 *
 * @author Joker.X
 */
class RuleEditorAppPreviewStateProvider : PreviewParameterProvider<RuleEditorAppUiState> {
    override val values: Sequence<RuleEditorAppUiState> = sequenceOf(
        RuleEditorAppUiState(
            loaded = true,
            appId = "tv.danmaku.bili",
            appName = "哔哩哔哩",
            groups = listOf(
                RuleEditorGroupRow(
                    scope = RuleGroupScope.App,
                    appId = "tv.danmaku.bili",
                    groupKey = 10,
                    name = "分段广告-首页推荐视频卡片广告",
                    desc = "点击右上角关闭",
                    ruleCount = 2,
                    valid = true,
                ),
                RuleEditorGroupRow(
                    scope = RuleGroupScope.App,
                    appId = "tv.danmaku.bili",
                    groupKey = 11,
                    name = "开屏广告-启动页跳过",
                    desc = null,
                    ruleCount = 1,
                    valid = false,
                ),
            ),
        ),
        RuleEditorAppUiState(
            loaded = true,
            appId = "com.example.empty",
            appName = "空规则组应用",
            groups = emptyList(),
        ),
    )
}
