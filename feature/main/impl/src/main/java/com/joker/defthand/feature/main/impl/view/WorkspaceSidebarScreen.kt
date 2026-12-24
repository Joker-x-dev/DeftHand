package com.joker.defthand.feature.main.impl.view

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.joker.defthand.core.ui.component.animation.AppCrossfade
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium as SpaceVerticalMediumSpacer
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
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
import com.joker.defthand.feature.main.impl.component.AiSidebarTab
import com.joker.defthand.feature.main.impl.component.RecordSidebarTab
import com.joker.defthand.feature.main.impl.component.RuleSidebarTab
import com.joker.defthand.feature.main.api.preview.AiSidebarPreviewData
import com.joker.defthand.feature.main.impl.component.SidebarPreferenceMargin
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.preference.RadioButtonLocation
import io.github.suqi8.coui.kmp.preference.RadioButtonPreference
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import io.github.suqi8.coui.kmp.theme.COUITheme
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
 * @param onCreateConversation 新建会话回调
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
    onCreateConversation: () -> Unit,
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
                onCreateConversation = onCreateConversation,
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
 * @param onCreateConversation 新建会话回调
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
    onCreateConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
) {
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
        // 模式卡片与条目区合成一个条目：列表的条目间距对零高度的动画同样生效，
        // 拆成多个条目会多出一份无法消除的空白，因此区块间距由条目内的固定间距承担。
        item {
            AppColumn {
                // 搜索展开时模式选择卡片与功能入口一同收起，避免占用搜索内容区域。
                AppCrossfade(
                    targetState = searching,
                    durationMillis = 200,
                    animateSize = true,
                    contentAlignment = Alignment.TopStart,
                ) { isSearching ->
                    if (!isSearching) {
                        Column {
                            SidebarModeCard(mode = mode, onModeChange = onModeChange)
                            // 模式卡片与下方内容保持统一区块间距，卡片收起时同步收起间距。
                            SpaceVerticalMediumSpacer()
                        }
                    }
                }
                // 功能入口卡片只属于 AI 模式，搜索期间收起。
                AppCrossfade(
                    targetState = mode == WorkspaceMode.AI && !searching,
                    durationMillis = 200,
                    animateSize = true,
                    contentAlignment = Alignment.TopStart,
                ) { visible ->
                    if (visible) {
                        Column {
                            // 浏览器入口与本页展示的当前对话保持一致，进入后看到的是该对话的页面。
                            AiSidebarFeatureCard(conversationId = aiCurrentConversationId)
                            // 功能入口卡片与会话列表之间保持与区块间距同档，使用设计系统令牌。
                            SpaceVerticalMediumSpacer()
                        }
                    }
                }
                // 模式条目区随模式切换淡入淡出，避免内容瞬间替换。
                AppCrossfade(
                    targetState = mode,
                    durationMillis = 200,
                    contentAlignment = Alignment.TopStart,
                ) {
                    when (it) {
                        WorkspaceMode.AI -> AiSidebarTab(
                            conversations = aiConversations,
                            currentId = aiCurrentConversationId,
                            keyword = keyword,
                            onCreate = onCreateConversation,
                            onSelect = onSelectConversation,
                            onRename = onRenameConversation,
                            onTogglePin = onTogglePin,
                            onDelete = onDeleteConversation,
                        )

                        WorkspaceMode.RULE -> RuleSidebarTab()
                        WorkspaceMode.RECORD -> RecordSidebarTab()
                        // 语音操控不展示聊天历史，侧边抽屉只保留模式单选卡片。
                        WorkspaceMode.VOICE_CONTROL -> Unit
                    }
                }
            }
        }
    }
}

/**
 * 抽屉内的执行模式单选卡片。
 *
 * 各工作模式互斥，选中项由右侧单选标记表达；抽屉属于窄栏场景，正文与摘要各降一号，
 * 避免条目过高挤压可见条目数。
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
    COUITheme(
        colors = COUITheme.colorScheme,
        textStyles = COUITheme.textStyles.copy(
            headlineXS = AppTextStyles.body1,
            bodyM = AppTextStyles.footnote1,
        ),
    ) {
        AppCard {
            // 所有工作模式同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
            AppListGroup {
                WorkspaceMode.entries.forEach { entry ->
                    item(key = entry.name) {
                        RadioButtonPreference(
                            title = stringResource(entry.titleResId),
                            summary = stringResource(entry.descResId),
                            selected = entry == mode,
                            startAction = {
                                CommonIcon(
                                    resId = entry.iconResId,
                                    contentDescription = null,
                                    size = SizeIconEntry,
                                )
                            },
                            radioButtonLocation = RadioButtonLocation.End,
                            // 抽屉属于窄栏场景，行内边距保持抽屉统一的紧凑取值。
                            insideMargin = SidebarPreferenceMargin,
                            onClick = { onModeChange(entry) },
                        )
                    }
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
            onCreateConversation = {},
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
            onCreateConversation = {},
            onSelectConversation = {},
            onRenameConversation = { _, _ -> },
            onTogglePin = { _, _ -> },
            onDeleteConversation = {},
        )
    }
}
