package com.joker.defthand.feature.main.impl.view

import com.joker.defthand.core.ui.component.animation.AppCrossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.main.impl.component.AiTopBarActions
import com.joker.defthand.feature.record.api.component.RecordCategoryHeader
import com.joker.defthand.feature.main.impl.component.RecordTopBarActions
import com.joker.defthand.feature.main.impl.component.RuleTopBarActions
import com.joker.defthand.feature.main.impl.component.SwipeSidebarLayout
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import com.joker.defthand.feature.main.impl.viewmodel.MainViewModel
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.IconButtonDefaults
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.main.api.workspace.WorkspaceContent
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.main.api.R as MainRes

/**
 * 首页路由入口。
 *
 * 首页容器与侧边抽屉共用同一份状态：模式、展开态与搜索输入都取自 [MainViewModel]，
 * 侧边抽屉的 AI 会话数据取自 [AiViewModel]，逐项收集后以参数下发给骨架与抽屉。
 *
 * @param viewModel 首页 ViewModel
 * @param aiViewModel AI 对话 ViewModel，与 AI 模式页面共用同一实例
 * @author Joker.X
 */
@Composable
fun MainRoute(
    viewModel: MainViewModel = hiltViewModel(),
) {
    // 当前工作模式，决定容器渲染哪一个模式页面。
    val mode by viewModel.mode.collectAsState()
    // 侧边栏展开态，驱动侧栏位移与主内容缩放。
    val sidebarOpen by viewModel.sidebarOpen.collectAsState()
    // 侧边栏搜索输入态是否展开。
    val sidebarSearching by viewModel.sidebarSearching.collectAsState()
    // 侧边栏搜索关键词，用于过滤 AI 会话条目。
    val sidebarKeyword by viewModel.sidebarKeyword.collectAsState()
    // 侧边栏 AI 会话列表与当前会话标识，取自进程级会话状态。
    val conversations by AiConversationState.conversations.collectAsState()
    val currentConversationId by AiConversationState.currentConversationId.collectAsState()
    // 当前用户资料，未登录时为 null，侧边栏据此展示登录引导。
    val userInfo by viewModel.userInfo.collectAsState()
    // 录制模式的分类与筛选：分类行由首页顶栏承载，数据取自进程级录制状态，
    // 这样进入录制模式时列表仍按首次加载流程走，不会因为提前创建 ViewModel 而跳过加载态。
    val recordCategories by RecordMacroState.categoriesFlow.collectAsState()
    val recordCategoryFilter by RecordMacroState.selectedCategoryIdFlow.collectAsState()

    // 收起侧栏的首帧先提交，避免同帧重建输入区和测量历史气泡。
    var pendingConversation by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingConversation, sidebarOpen) {
        val target = pendingConversation ?: return@LaunchedEffect
        if (sidebarOpen) return@LaunchedEffect
        withFrameNanos { }
        AiConversationState.selectConversation(target)
        pendingConversation = null
    }

    MainScreen(
        mode = mode,
        sidebarOpen = sidebarOpen,
        sidebarSearching = sidebarSearching,
        sidebarKeyword = sidebarKeyword,
        aiConversations = conversations,
        aiCurrentConversationId = currentConversationId,
        userInfo = userInfo,
        onModeChange = viewModel::onModeSelected,
        onSidebarOpenChange = viewModel::onSidebarOpenChange,
        onSidebarSearchToggle = viewModel::onSidebarSearchToggle,
        onSidebarKeywordChange = viewModel::onSidebarKeywordChange,
        recordCategories = recordCategories,
        recordCategoryFilter = recordCategoryFilter,
        onRecordCategorySelected = RecordMacroState::selectCategory,
        onRecordCategoryAdd = { name -> RecordMacroState.addCategory(name) },
        onRecordCategoryRename = RecordMacroState::renameCategory,
        onRecordCategoryDelete = RecordMacroState::deleteCategory,
        onCreateConversation = {
            // 当前会话还空着就直接收起抽屉，不再新建，避免连续产生空会话。
            AiConversationState.newConversationIfNeeded(onBlocked = {})
            viewModel.onSidebarOpenChange(false)
        },
        onSelectConversation = { id ->
            pendingConversation = id
            viewModel.onSidebarOpenChange(false)
        },
        onRenameConversation = AiConversationState::renameConversation,
        onTogglePin = AiConversationState::setPinned,
        onDeleteConversation = AiConversationState::deleteConversation,
    )
}

/**
 * 首页骨架。
 *
 * 使用 [AppScaffold] 承载页面背景、顶栏模糊与弹层宿主；顶栏固定为「菜单 / 当前模式 / 模式专属动作」，
 * 下方同一时刻只渲染一个模式页面。状态栏与底部安全区由各模式页面自己的 Scaffold 处理，
 * 因此这里只把顶栏内容高度透传给模式页面。
 *
 * @param mode 当前工作模式
 * @param sidebarOpen 侧边栏是否展开
 * @param sidebarSearching 侧边栏搜索输入态是否展开
 * @param sidebarKeyword 侧边栏搜索关键词
 * @param aiConversations 侧边抽屉的 AI 会话列表
 * @param aiCurrentConversationId 当前对话会话标识
 * @param userInfo 当前用户资料，未登录时为 null
 * @param onModeChange 切换模式回调
 * @param onSidebarOpenChange 侧边栏展开态变化回调
 * @param onSidebarSearchToggle 侧边栏搜索入口点击回调
 * @param onSidebarKeywordChange 侧边栏搜索关键词变化回调
 * @param recordCategories 录制模式的用户自建分类
 * @param recordCategoryFilter 录制模式当前选中的分类标识
 * @param onRecordCategorySelected 录制分类筛选回调
 * @param onRecordCategoryAdd 新建录制分类回调，接收新分类名称
 * @param onRecordCategoryRename 重命名录制分类回调，接收分类标识与新名称
 * @param onRecordCategoryDelete 删除录制分类回调
 * @param onCreateConversation 新建 AI 会话回调
 * @param onSelectConversation 切换 AI 会话回调
 * @param onRenameConversation 重命名 AI 会话回调
 * @param onTogglePin 置顶 AI 会话回调
 * @param onDeleteConversation 删除 AI 会话回调
 * @author Joker.X
 */
@Composable
fun MainScreen(
    mode: WorkspaceMode = WorkspaceMode.AI,
    sidebarOpen: Boolean = false,
    sidebarSearching: Boolean = false,
    sidebarKeyword: String = "",
    aiConversations: List<AiConversation> = emptyList(),
    aiCurrentConversationId: String? = null,
    userInfo: User? = null,
    onModeChange: (WorkspaceMode) -> Unit = {},
    onSidebarOpenChange: (Boolean) -> Unit = {},
    onSidebarSearchToggle: () -> Unit = {},
    onSidebarKeywordChange: (String) -> Unit = {},
    recordCategories: List<RecordCategory> = emptyList(),
    recordCategoryFilter: String = RecordMacroState.ALL_CATEGORY_ID,
    onRecordCategorySelected: (String) -> Unit = {},
    onRecordCategoryAdd: (String) -> Unit = {},
    onRecordCategoryRename: (String, String) -> Unit = { _, _ -> },
    onRecordCategoryDelete: (String) -> Unit = {},
    onCreateConversation: () -> Unit = {},
    onSelectConversation: (String) -> Unit = {},
    onRenameConversation: (String, String) -> Unit = { _, _ -> },
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteConversation: (String) -> Unit = {},
) {
    // 状态栏高度：顶栏叠在内容之上，需要自行让开状态栏。
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // 顶栏内容高度：录制模式的分类行会改变高度，按实测值下发给模式页面，
    // 避免用固定常量估算导致内容顶部留白过多或过少。
    // 状态栏与底部安全区仍由各模式页面自己的 AppScaffold 处理。
    val density = LocalDensity.current
    var topInset by remember {
        mutableStateOf(IconButtonDefaults.MinHeight + SpaceVerticalSmall * 2)
    }

    SwipeSidebarLayout(
        open = sidebarOpen,
        onOpenChange = onSidebarOpenChange,
        sidebarContent = {
            WorkspaceSidebarScreen(
                mode = mode,
                searching = sidebarSearching,
                keyword = sidebarKeyword,
                aiConversations = aiConversations,
                aiCurrentConversationId = aiCurrentConversationId,
                userInfo = userInfo,
                // 切换模式只替换抽屉内容，抽屉保持展开。
                onModeChange = onModeChange,
                onSearchToggle = onSidebarSearchToggle,
                onKeywordChange = onSidebarKeywordChange,
                onCreateConversation = onCreateConversation,
                onSelectConversation = onSelectConversation,
                onRenameConversation = onRenameConversation,
                onTogglePin = onTogglePin,
                onDeleteConversation = onDeleteConversation,
            )
        },
    ) {
        AppScaffold(
            showBackIcon = false,
            // 顶栏由自定义内容承载：菜单、模式胶囊与模式专属动作。
            // 顶栏由首页统一承载：模式行下方是当前模式的附加内容，
            // 录制模式的分类筛选因此与顶栏同属一层，模糊与滚动联动不会断开。
            topBar = {
                Column(modifier = Modifier.padding(top = statusBarTop)) {
                    Column(
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            // 顶栏内容的实测高度即模式页面需要避让的高度。
                            topInset = with(density) { coordinates.size.height.toDp() }
                        },
                    ) {
                        WorkspaceTopBar(
                            mode = mode,
                            onOpenMenu = { onSidebarOpenChange(true) },
                            onModeChange = onModeChange,
                            onCreateConversation = onCreateConversation,
                        )
                        if (mode == WorkspaceMode.RECORD) {
                            RecordCategoryHeader(
                                categories = recordCategories,
                                selectedCategoryId = recordCategoryFilter,
                                onCategorySelected = onRecordCategorySelected,
                                onAddCategory = onRecordCategoryAdd,
                                onRenameCategory = onRecordCategoryRename,
                                onDeleteCategory = onRecordCategoryDelete,
                                modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                            )
                        }
                    }
                }
            },
            // 顶栏表面色同时作为凝光渐变底色与无模糊能力时的回退底色；
            // 自绘顶栏本身不绘制不透明背景，凝光生效时由凝光层承担栏底。
            topBarColor = AppColors.surfaceContainer,
            // 无标题页签：顶栏不参与大标题折叠。
            useLargeTopBar = false,
            // 顶栏高度由各模式页面按实测 topInset 自行避让；骨架不再叠加滚动联动，避免与模式页面重复消费。
            nestedScrollInScaffold = false,
            contentShouldConsumePadding = true,
            // 状态栏与底部安全区由各模式页面自己的 Scaffold 处理，容器层不重复叠加。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomSafeArea = false,
        ) {
            MainContent(
                mode = mode,
                topInset = topInset,
                // 侧栏展开时键盘属于抽屉，主页面不再响应键盘高度。
                imeEnabled = !sidebarOpen,
                onModeChange = onModeChange,
                onCreateConversation = onCreateConversation,
            )
        }
    }
}

/**
 * 首页内容。
 *
 * 承载当前模式页面；顶栏、弹层宿主与模糊层均由 [AppScaffold] 提供。
 *
 * @param mode 当前工作模式
 * @param topInset 模式页面需要避让的顶部高度
 * @param imeEnabled 模式页面是否响应键盘高度
 * @param onModeChange 切换模式回调
 * @param onCreateConversation 新建 AI 会话回调
 * @author Joker.X
 */
@Composable
private fun MainContent(
    mode: WorkspaceMode,
    topInset: Dp,
    imeEnabled: Boolean,
    onModeChange: (WorkspaceMode) -> Unit,
    onCreateConversation: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.surface),
    ) {
        when (mode) {
            WorkspaceMode.AI -> WorkspaceContent.ai?.invoke(topInset, imeEnabled)
            WorkspaceMode.RULE -> WorkspaceContent.rule?.invoke(topInset)
            WorkspaceMode.RECORD -> WorkspaceContent.record?.invoke(topInset)
            WorkspaceMode.VOICE_CONTROL -> WorkspaceContent.voiceControl?.invoke(topInset)
        }
    }
}

/**
 * 首页顶栏。
 *
 * 左侧为菜单入口与当前模式胶囊，右侧放当前模式专属动作：AI 模式为新对话与设置，规则与录制为市场入口，语音操控不展示动作。
 *
 * @param mode 当前工作模式
 * @param onOpenMenu 打开侧边栏回调
 * @param onModeChange 切换模式回调
 * @param onCreateConversation 新建 AI 会话回调
 * @author Joker.X
 */
@Composable
private fun WorkspaceTopBar(
    mode: WorkspaceMode,
    onOpenMenu: () -> Unit,
    onModeChange: (WorkspaceMode) -> Unit,
    onCreateConversation: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = SpaceHorizontalMedium,
                vertical = SpaceVerticalSmall,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            painter = painterResource(MainRes.drawable.ic_tabler_menu_2),
            contentDescription = stringResource(MainRes.string.workspace_open_menu),
            onClick = onOpenMenu,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        // 模式胶囊与菜单共用一个锚点容器，菜单自胶囊左下角展开。
        var modeMenuExpanded by remember { mutableStateOf(false) }
        Box {
            // 胶囊沿用 COUI 顶栏按钮材质：宽大于高时按钮按軟胶囊平滑圆角绘制，
            // 并自带聚光、描边与按压缩放，与同排的圆形按钮保持同一材质层级。
            // 不指定底色：材质面板自身负责半透明填充，与同排圆形按钮保持一致的通透感。
            // 图标按钮使用 cornerRadius 参数，AppIconButton 未暴露该能力，保留 COUI IconButton。
            IconButton(
                onClick = { modeMenuExpanded = !modeMenuExpanded },
                material = true,
                cornerRadius = IconButtonDefaults.CornerRadius,
                minHeight = IconButtonDefaults.MinHeight,
            ) {
                Row(
                    // 不叠加 animateContentSize：它自带边界裁剪，会把材质面板的投影裁成方形。
                    modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    AppCrossfade(
                        targetState = mode,
                        durationMillis = 160,
                        animateSize = true,
                    ) { current ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CommonIcon(
                                painter = painterResource(current.iconResId),
                                contentDescription = null,
                                size = 17.dp,
                                tint = AppColors.onSurface,
                            )
                            Spacer(modifier = Modifier.width(SpaceVerticalXSmall))
                            AppText(
                                text = stringResource(current.titleResId),
                                level = AppTextLevel.CAPTION,
                                color = AppColors.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(SpaceVerticalXSmall))
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_chevron_down),
                        contentDescription = null,
                        size = 16.dp,
                        tint = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
            AppListPopup(
                show = modeMenuExpanded,
                onDismissRequest = { modeMenuExpanded = false },
                alignment = AppPopupAlignment.START,
                groups = listOf(
                    AppDropdownGroup(
                        items = WorkspaceMode.entries.map { item ->
                            AppDropdownItem(
                                text = stringResource(item.titleResId),
                                selected = item == mode,
                                icon = { iconModifier ->
                                    CommonIcon(
                                        painter = painterResource(item.iconResId),
                                        contentDescription = null,
                                        modifier = iconModifier,
                                        size = 20.dp,
                                        tint = if (item == mode) {
                                            AppColors.primary
                                        } else {
                                            AppColors.onSurfaceVariantSummary
                                        },
                                    )
                                },
                                onClick = {
                                    onModeChange(item)
                                    modeMenuExpanded = false
                                },
                            )
                        },
                    ),
                ),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        // 右侧动作随模式变化：AI 为新对话与设置，规则为新增菜单与设置，录制为市场入口。
        // 淡入淡出使用逐帧混合：AnimatedContent 的过渡会给材质按钮套离屏层，按钮在切换期间变灰。
        AppCrossfade(
            targetState = mode,
            durationMillis = 180,
            animateSize = true,
            contentAlignment = Alignment.CenterEnd,
        ) {
            when (it) {
                WorkspaceMode.AI -> AiTopBarActions(onNewConversation = onCreateConversation)
                WorkspaceMode.RULE -> RuleTopBarActions()
                WorkspaceMode.RECORD -> RecordTopBarActions()
                // 语音操控页不展示市场入口，也不沿用新建聊天动作。
                WorkspaceMode.VOICE_CONTROL -> Unit
            }
        }
    }
}

/** 首页浅色预览。 */
@ScreenPreviewMultiDevice
@Composable
private fun MainScreenPreview() {
    AppTheme { MainScreen() }
}

/** 首页深色预览。 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun MainScreenPreviewDark() {
    AppTheme(darkTheme = true) { MainScreen() }
}
