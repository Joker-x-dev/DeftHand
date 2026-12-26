package com.joker.defthand.feature.main.impl.view

import com.joker.defthand.core.ui.component.list.animatedPageItem
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.ui.component.preference.AppRadioButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.navigation.LocalSharedTransitionScope
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.feature.system.api.navigation.SystemNavigator
import com.joker.defthand.feature.user.api.navigation.UserNavigator
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.image.SharedElementAvatar
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.BottomBarGlow
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.scaffold.LocalPageBackdrop
import com.joker.defthand.core.ui.component.scaffold.LocalTopBarBackgroundColor
import com.joker.defthand.core.ui.component.scaffold.LocalTopBarGlowActive
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.feature.main.impl.component.AiSidebarFeatureCard
import com.joker.defthand.feature.main.impl.component.AiSidebarDialogs
import com.joker.defthand.feature.main.impl.component.aiSidebarBatchItems
import com.joker.defthand.feature.main.impl.component.aiSidebarItems
import com.joker.defthand.feature.main.impl.component.aiSidebarSearchItems
import com.joker.defthand.feature.main.impl.component.groupAiConversations
import com.joker.defthand.feature.main.impl.component.rememberAiSidebarState
import com.joker.defthand.feature.main.impl.component.RecordSidebarTab
import com.joker.defthand.feature.main.impl.component.RuleSidebarTab
import com.joker.defthand.feature.main.api.preview.AiSidebarPreviewData
import com.joker.defthand.feature.main.impl.component.SidebarPreferenceMargin
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.ui.component.card.AppCard

/** 侧边栏头像直径。 */
private val SidebarAvatarSize = 40.dp

/**
 * 侧边抽屉骨架。
 *
 * 抽屉不是可导航页面，而是首页容器的一层覆盖内容：自身不持有模式、展开态与搜索态，
 * 全部经参数下发，事件回调直接回到首页容器。顶部栏不显示标题，由左侧用户区与右侧搜索入口构成。
 *
 * @param mode 当前工作模式
 * @param searching 搜索输入态是否展开
 * @param keyword 搜索关键词
 * @param aiConversations AI 会话列表，AI 模式下用于渲染会话条目
 * @param aiCurrentConversationId 当前对话会话标识
 * @param userInfo 当前用户资料，未登录时为 null
 * @param onModeChange 切换模式回调
 * @param onSearchToggle 搜索状态切换回调
 * @param onKeywordChange 关键词变化回调
 * @param onSelectConversation 切换会话回调
 * @param onRenameConversation 重命名会话回调
 * @param onTogglePin 置顶开关回调
 * @param onDeleteConversation 删除会话回调
 * @author Joker.X
 */
@Composable
fun WorkspaceSidebarScreen(
    mode: WorkspaceMode,
    searching: Boolean,
    keyword: String,
    aiConversations: List<AiConversation>,
    aiCurrentConversationId: String?,
    userInfo: User?,
    onModeChange: (WorkspaceMode) -> Unit,
    onSearchToggle: () -> Unit,
    onKeywordChange: (String) -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
) {
    // 抽屉表面色在组合期取值，绘制 lambda 内只使用结果。
    val surfaceColor = AppColors.surface
    // 工具栏搜索状态，展开与收起同步回首页容器的搜索态。
    val searchState = rememberAppToolbarSearchState(initiallyExpanded = searching)
    // 外部搜索态变化时驱动工具栏搜索展开或收起。
    LaunchedEffect(searching) {
        if (searching && !searchState.expanded) {
            searchState.expand()
        } else if (!searching && searchState.expanded) {
            searchState.collapse()
        }
    }
    // 工具栏搜索交互导致展开态变化时通知首页容器同步。
    LaunchedEffect(searchState.expanded) {
        if (searchState.expanded != searching) {
            onSearchToggle()
        }
    }
    // 非 AI 模式不提供搜索入口，切换模式时收起已展开的搜索。
    LaunchedEffect(mode) {
        if (mode != WorkspaceMode.AI && searchState.expanded) {
            searchState.collapse()
        }
    }

    AppScaffold(
        showBackIcon = false,
        contentShouldConsumePadding = true,
        // 无标题页签：顶部栏固定承载用户区与搜索入口，不参与大标题折叠。
        useLargeTopBar = false,
        // 抽屉内容自行消费内边距并自绘顶部栏，骨架不注册滚动联动。
        nestedScrollInScaffold = false,
        // 抽屉底部承载设置与权限中心，与主页面底部栏同层；凝光方向与顶部栏镜像，自底边向上渐隐。
        bottomBar = {
            BottomBarGlow(
                // 取样源取本骨架的录制层：抽屉列表滚到栏下方时被采样，且不会采到栏自身。
                backdrop = LocalPageBackdrop.current,
                enabled = LocalAppSettings.current.enableBlur,
                baseColor = surfaceColor,
            ) {
                SidebarBottomActions()
            }
        },
        topBar = {
            SmallTopAppBar(
                title = "",
                // 顶部栏底色取自 Scaffold，凝光生效时为透明，模糊层才能透出来。
                color = LocalTopBarBackgroundColor.current,
                // 凝光自带栏底渐隐带，分隔线会与渐隐带叠成一道硬边。
                showDivider = !LocalTopBarGlowActive.current,
                navigationIcon = {
                    // 搜索展开时头像随顶栏其余内容淡出，避免与浮动搜索框重叠。
                    Box(modifier = Modifier.appToolbarSearchItem(searchState)) {
                        SidebarUserArea(userInfo = userInfo)
                    }
                },
                actions = {
                    if (mode == WorkspaceMode.AI) {
                        // 与其余页面顶栏搜索入口保持同一图标尺寸与样式，保证展开收起动画衔接一致。
                        AppIconButton(
                            painter = painterResource(CoreRes.drawable.ic_tabler_search),
                            contentDescription = stringResource(MainRes.string.workspace_sidebar_search),
                            onClick = { searchState.expand() },
                            modifier = Modifier.appToolbarSearchEntry(searchState),
                        )
                    }
                },
            )
        },
        toolbarSearchState = searchState,
        toolbarSearchBar = {
            AppToolbarSearchBar(
                state = searchState,
                query = keyword,
                onQueryChange = onKeywordChange,
                searchHintResId = MainRes.string.workspace_sidebar_search,
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            WorkspaceSidebarContent(
                contentPadding = paddingValues,
                mode = mode,
                searching = searching,
                keyword = keyword,
                aiConversations = aiConversations,
                aiCurrentConversationId = aiCurrentConversationId,
                userInfo = userInfo,
                onModeChange = onModeChange,
                onKeywordChange = onKeywordChange,
                onSelectConversation = onSelectConversation,
                onRenameConversation = onRenameConversation,
                onTogglePin = onTogglePin,
                onDeleteConversation = onDeleteConversation,
            )
        }
    }
}

/**
 * 侧边抽屉内容。
 *
 * 只负责成功状态下的最终布局：执行模式单选卡片与当前模式条目区；搜索期间模式卡片随搜索态收起。
 *
 * @param contentPadding 骨架提供的系统栏与顶部栏内边距
 * @param mode 当前工作模式
 * @param searching 搜索输入态是否展开
 * @param keyword 搜索关键词
 * @param aiConversations AI 会话列表
 * @param aiCurrentConversationId 当前对话会话标识
 * @param userInfo 当前用户资料，未登录时为 null
 * @param onModeChange 切换模式回调
 * @param onKeywordChange 关键词变化回调
 * @param onSelectConversation 切换会话回调
 * @param onRenameConversation 重命名会话回调
 * @param onTogglePin 置顶开关回调
 * @param onDeleteConversation 删除会话回调
 * @author Joker.X
 */
@Composable
private fun WorkspaceSidebarContent(
    contentPadding: PaddingValues,
    mode: WorkspaceMode,
    searching: Boolean,
    keyword: String,
    aiConversations: List<AiConversation>,
    aiCurrentConversationId: String?,
    userInfo: User?,
    onModeChange: (WorkspaceMode) -> Unit,
    onKeywordChange: (String) -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
) {
    val aiState = rememberAiSidebarState()
    // 非搜索态按置顶与时间划分会话分组，空分组不展示。
    val aiGroups = remember(aiConversations, aiState.now) {
        groupAiConversations(aiConversations, aiState.now)
    }
    // 搜索态按标题过滤会话，结果平铺展示。
    val filteredConversations = remember(aiConversations, keyword) {
        if (keyword.isBlank()) {
            aiConversations
        } else {
            aiConversations.filter { it.title.contains(keyword, ignoreCase = true) }
        }
    }
    // 多选态切换为批量列表，由分组标题的多选入口进入，退出或切换场景后回到分组视图。
    val aiSelecting = aiState.batchSelecting
    // 搜索关键词变化时重置搜索分页，避免沿用上一次的加载范围。
    LaunchedEffect(keyword) {
        aiState.resetSearchLimit()
    }
    // 切换模式或进入搜索时退出批量操作，避免选择状态跨视图残留。
    LaunchedEffect(mode, searching) {
        if (mode != WorkspaceMode.AI || searching) {
            aiState.clearSelection()
        }
    }
    // 会话被移除后同步收缩选择集合，避免选中已不存在的会话。
    LaunchedEffect(aiConversations) {
        aiState.selection.retain(aiConversations.mapTo(HashSet()) { it.id })
        if (aiConversations.isEmpty()) {
            aiState.clearSelection()
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        MiuixPageLazyColumn(
            modifier = Modifier.fillMaxSize(),
            // 抽屉是紧凑列表：关闭首尾占位条目带来的间距，顶部按卡片间距单独补一份。
            edgeSpacing = false,
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + SpaceVerticalMedium,
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // 搜索展开时模式选择卡片与功能入口一同收起，避免占用搜索内容区域。
            if (!searching) {
                animatedPageItem("workspace-mode") {
                    SidebarModeCard(mode = mode, onModeChange = onModeChange)
                }
            }
            // 功能入口卡片只属于 AI 模式，搜索期间收起。
            if (mode == WorkspaceMode.AI && !searching) {
                animatedPageItem("workspace-feature") {
                    // 浏览器入口与本页展示的当前对话保持一致，进入后看到的是该对话的页面。
                    AiSidebarFeatureCard(conversationId = aiCurrentConversationId)
                }
            }
            when (mode) {
                WorkspaceMode.AI -> {
                    when {
                        searching -> aiSidebarSearchItems(
                            conversations = filteredConversations,
                            currentId = aiCurrentConversationId,
                            state = aiState,
                            onSelect = onSelectConversation,
                            onRename = onRenameConversation,
                            onTogglePin = onTogglePin,
                            onDelete = onDeleteConversation,
                        )
                        aiSelecting -> aiSidebarBatchItems(
                            conversations = aiConversations,
                            state = aiState,
                        )
                        else -> aiSidebarItems(
                            groups = aiGroups,
                            currentId = aiCurrentConversationId,
                            state = aiState,
                            onSelect = onSelectConversation,
                            onRename = onRenameConversation,
                            onTogglePin = onTogglePin,
                            onDelete = onDeleteConversation,
                        )
                    }
                }

                WorkspaceMode.RULE -> animatedPageItem("workspace-rule") { RuleSidebarTab() }
                WorkspaceMode.RECORD -> animatedPageItem("workspace-record") { RecordSidebarTab() }
                // 语音操控不展示聊天历史，侧边抽屉只保留模式单选卡片。
                WorkspaceMode.VOICE_CONTROL -> Unit
            }
        }
        // 对话框挂在列表外，条目回收或滚出可视区域时保持完整。
        AiSidebarDialogs(
            state = aiState,
            onRename = onRenameConversation,
            onDelete = onDeleteConversation,
        )
    }
}

/**
 * 抽屉内的执行模式单选卡片。
 *
 * 工作模式互斥，整行切换模式，右侧单选标记只展示选择状态。
 *
 * @param mode 当前工作模式
 * @param onModeChange 切换模式回调
 * @author Joker.X
 */
@Composable
private fun SidebarModeCard(
    mode: WorkspaceMode,
    onModeChange: (WorkspaceMode) -> Unit,
) {
    AppCard {
        AppListGroup {
            WorkspaceMode.entries.forEach { entry ->
                item(key = entry.name) {
                    val selected = entry == mode
                    AppBasicComponent(
                        title = stringResource(entry.titleResId),
                        summary = stringResource(entry.descResId),
                        startAction = { AppPreferenceIcon(entry.iconResId) },
                        endActions = { AppRadioButton(selected = selected, onClick = null) },
                        insideMargin = SidebarPreferenceMargin,
                        role = Role.RadioButton,
                        modifier = Modifier.semantics { this.selected = selected },
                        onClick = { onModeChange(entry) },
                    )
                }
            }
        }
    }
}

/**
 * 抽屉顶部栏左侧的用户区。
 *
 * 头像复用个人中心的共享元素组件，点击后进入个人中心并播放转场动画；
 * 未登录时展示登录引导，点击进入登录页。昵称取自全局用户状态，缺失时回退到引导文案。
 *
 * @param userInfo 当前用户资料，未登录时为 null
 * @author Joker.X
 */
@Composable
private fun SidebarUserArea(userInfo: User?) {
    // 未登录时昵称为空，回退到登录引导文案，避免顶部区域空白。
    val loggedIn = userInfo != null
    val title = userInfo?.nickName?.takeIf { it.isNotBlank() }
        ?: stringResource(MainRes.string.me_not_logged_in)
    // 共享元素转场所需的作用域，由 NavDisplay 在 NavEntry 内提供。
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedContentScope = LocalNavAnimatedContentScope.current

    Row(
        modifier = Modifier.clickable {
            if (loggedIn) {
                UserNavigator.toProfile(avatarUrl = userInfo?.avatarUrl.orEmpty())
            } else {
                AuthNavigator.toLogin()
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SharedElementAvatar(
            avatarUrl = if (loggedIn) userInfo?.avatarUrl else null,
            size = SidebarAvatarSize,
            sharedTransitionScope = sharedTransitionScope,
            animatedContentScope = animatedContentScope,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalMedium))
        AppText(
            text = title,
            style = AppTextStyles.headline2,
            color = AppColors.onSurface,
        )
    }
}


/**
 * 抽屉底部动作。
 *
 * 设置与权限中心都是圆形图标按钮，图标在上、文字在下，从左依次排列。
 *
 * @author Joker.X
 */
@Composable
private fun SidebarBottomActions() {
    // 底部栏叠在系统导航条之上，需要自行让出安全区高度。
    val navigationBarPadding = bottomSafeArea()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 底色与模糊层由底部栏的 COUI 视图模糊提供，此处只保留内边距。
            .padding(
                start = SpaceHorizontalLarge,
                end = SpaceHorizontalLarge,
                top = SpaceVerticalMedium,
                bottom = SpaceVerticalMedium + navigationBarPadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge),
    ) {
        SidebarBottomAction(
            painter = MainRes.drawable.ic_tabler_settings,
            label = MainRes.string.workspace_sidebar_settings,
            onClick = { SystemNavigator.toSettings() },
        )
        SidebarBottomAction(
            painter = MainRes.drawable.ic_tabler_shield,
            label = MainRes.string.workspace_sidebar_permission,
            onClick = { SystemNavigator.toPermissionCenter() },
        )
    }
}

/**
 * 抽屉底部的单个圆形动作。
 *
 * @param painter 图标资源
 * @param label 按钮文案资源
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun SidebarBottomAction(
    @DrawableRes painter: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CircleIconButton(
            painter = painterResource(painter),
            contentDescription = stringResource(label),
            onClick = onClick,
        )
        Spacer(modifier = Modifier.height(SpaceVerticalXSmall))
        AppText(
            text = stringResource(label),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 侧边抽屉浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun WorkspaceSidebarPreview() {
    AppTheme {
        WorkspaceSidebarScreen(
            mode = WorkspaceMode.AI,
            searching = false,
            keyword = "",
            aiConversations = AiSidebarPreviewData.conversations,
            aiCurrentConversationId = AiSidebarPreviewData.conversations.firstOrNull()?.id,
            userInfo = null,
            onModeChange = {},
            onSearchToggle = {},
            onKeywordChange = {},
            onSelectConversation = {},
            onRenameConversation = { _, _ -> },
            onTogglePin = { _, _ -> },
            onDeleteConversation = {},
        )
    }
}

/**
 * 侧边抽屉深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun WorkspaceSidebarDarkPreview() {
    AppTheme(darkTheme = true) {
        WorkspaceSidebarScreen(
            mode = WorkspaceMode.RULE,
            searching = false,
            keyword = "",
            aiConversations = AiSidebarPreviewData.conversations,
            aiCurrentConversationId = AiSidebarPreviewData.conversations.firstOrNull()?.id,
            userInfo = null,
            onModeChange = {},
            onSearchToggle = {},
            onKeywordChange = {},
            onSelectConversation = {},
            onRenameConversation = { _, _ -> },
            onTogglePin = { _, _ -> },
            onDeleteConversation = {},
        )
    }
}
