package com.joker.defthand.feature.voicecontrol.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogListItem as AppDialogListItemData
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppListDialog
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.navigation.SystemNavigator
import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import com.joker.defthand.feature.voicecontrol.impl.R
import com.joker.defthand.feature.voicecontrol.impl.component.VoiceControlHeroCard
import com.joker.defthand.feature.voicecontrol.impl.component.VoiceControlTargetAppPickerDialog
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlLoginError
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlSessionError
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlSessionPhase
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlAccessibilityStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlAccountStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlNotice
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlPrimaryAction
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlPrivilegeStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlTargetApp
import com.joker.defthand.feature.voicecontrol.impl.preview.VoiceControlPreviewData
import com.joker.defthand.feature.voicecontrol.impl.state.VoiceControlUiState
import com.joker.defthand.feature.voicecontrol.impl.viewmodel.VoiceControlViewModel
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 语音操控模式路由入口。
 *
 * 收集页面阶段、账号、权限、偏好、目标应用与目标选择器状态并绑定 ViewModel 事件；
 * 页面回到前台时触发一次性授权意图校验。
 *
 * @param topInset 首页共用顶栏高度
 * @author Joker.X
 */
@Composable
fun VoiceControlRoute(
    topInset: Dp = 0.dp,
) {
    // 语音操控页面 ViewModel，由 Hilt 注入。
    val viewModel: VoiceControlViewModel = hiltViewModel()
    // 应用上下文，用于检查麦克风运行时权限。
    val context = LocalContext.current
    // 页面阶段：加载中或就绪。
    val uiState by viewModel.uiState.collectAsState()
    // 账号状态：未授权、未登录、已登录、过期或无资格。
    val accountStatus by viewModel.accountStatus.collectAsState()
    // 无障碍服务状态：未开启、等待连接或已连接。
    val accessibilityStatus by viewModel.accessibilityStatus.collectAsState()
    // 高级权限状态：未连接、连接中或已连接。
    val privilegeStatus by viewModel.privilegeStatus.collectAsState()
    // 语音操控独立偏好：小窗、目标应用、手动操作与反馈。
    val preferences by viewModel.preferences.collectAsState()
    // 当前生效的小窗目标应用，未选择或已失效时为 null。
    val targetApp by viewModel.targetApp.collectAsState()
    // 可选目标应用列表。
    val targetApps by viewModel.targetApps.collectAsState()
    // 主按钮当前动作。
    val primaryAction by viewModel.primaryAction.collectAsState()
    // 需要展示的原因提示。
    val notice by viewModel.notice.collectAsState()
    // 目标应用选择器是否显示。
    val targetSelectorVisible by viewModel.targetSelectorVisible.collectAsState()
    // 登录流程是否进行中。
    val isLoggingIn by viewModel.isLoggingIn.collectAsState()
    // 最近一次登录失败原因。
    val loginError by viewModel.loginError.collectAsState()
    // 账号操作菜单是否显示。
    val accountMenuVisible by viewModel.accountMenuVisible.collectAsState()
    // 语音会话阶段。
    val sessionPhase by viewModel.sessionPhase.collectAsState()
    // 最近一次语音会话错误。
    val sessionError by viewModel.sessionError.collectAsState()
    // 待展示的屏幕采集授权请求。
    val captureRequest by viewModel.captureRequest.collectAsState()

    // 麦克风运行时权限请求，授权后继续启动语音会话。
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.onPrimaryActionClick()
    }

    // 系统屏幕采集授权请求，结果交给 ViewModel 转交会话服务。
    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onScreenCaptureResult(result.resultCode, result.data)
    }
    LaunchedEffect(captureRequest) {
        val intent = captureRequest ?: return@LaunchedEffect
        viewModel.onCaptureRequestConsumed()
        captureLauncher.launch(intent)
    }

    // 页面回到前台时校验待处理的小窗授权意图。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPageResumed()
    }

    VoiceControlScreen(
        topInset = topInset,
        uiState = uiState,
        accountStatus = accountStatus,
        accessibilityStatus = accessibilityStatus,
        privilegeStatus = privilegeStatus,
        preferences = preferences,
        targetApp = targetApp,
        targetApps = targetApps,
        primaryAction = primaryAction,
        notice = notice,
        targetSelectorVisible = targetSelectorVisible,
        isLoggingIn = isLoggingIn,
        loginError = loginError,
        accountMenuVisible = accountMenuVisible,
        sessionPhase = sessionPhase,
        sessionError = sessionError,
        onPrimaryClick = {
            // 开始操控前先确认麦克风权限，避免会话启动后收音失败。
            val needsMicrophone = primaryAction == VoiceControlPrimaryAction.START &&
                sessionPhase == VoiceControlSessionPhase.IDLE &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            if (needsMicrophone) {
                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                viewModel.onPrimaryActionClick()
            }
        },
        onAccountClick = viewModel::onAccountClick,
        onPipEnabledChange = viewModel::onPipEnabledChange,
        onTargetAppClick = viewModel::onTargetAppRowClick,
        onTargetAppSelected = viewModel::onTargetAppSelected,
        onTargetSelectorDismiss = viewModel::onTargetSelectorDismiss,
        onManualOperateEnabledChange = viewModel::onManualOperateEnabledChange,
        onFeedbackEnabledChange = viewModel::onFeedbackEnabledChange,
        onNoticeDismiss = viewModel::onNoticeDismiss,
        onAccountMenuDismiss = viewModel::onAccountMenuDismiss,
        onSwitchAccountClick = viewModel::onSwitchAccountClick,
        onLogoutClick = viewModel::onLogoutClick,
        onLoginErrorDismiss = viewModel::onLoginErrorDismiss,
        onStopSessionClick = viewModel::onStopSessionClick,
        onSessionErrorDismiss = viewModel::onSessionErrorDismiss,
    )
}

/**
 * 语音操控页面骨架。
 *
 * 负责页面阶段分支、原因提示对话框与目标应用选择器；成功阶段由 Content 绘制最终布局。
 * 顶部栏与侧边抽屉由首页容器统一提供。
 *
 * @param topInset 首页共用顶栏高度
 * @param uiState 页面阶段
 * @param accountStatus 账号状态
 * @param accessibilityStatus 无障碍服务状态
 * @param privilegeStatus 高级权限状态
 * @param preferences 语音操控本地偏好
 * @param targetApp 当前生效的目标应用
 * @param targetApps 可选目标应用列表
 * @param primaryAction 主按钮动作
 * @param notice 需要展示的原因提示
 * @param targetSelectorVisible 目标应用选择器是否显示
 * @param isLoggingIn 登录流程是否进行中
 * @param loginError 最近一次登录失败原因
 * @param accountMenuVisible 账号操作菜单是否显示
 * @param sessionPhase 语音会话阶段
 * @param sessionError 最近一次语音会话错误
 * @param onPrimaryClick 主按钮点击回调
 * @param onAccountClick 账号行点击回调
 * @param onPipEnabledChange 小窗打开开关回调
 * @param onTargetAppClick 目标应用行点击回调
 * @param onTargetAppSelected 选择目标应用回调
 * @param onTargetSelectorDismiss 关闭目标应用选择器回调
 * @param onManualOperateEnabledChange 允许手动操作开关回调
 * @param onFeedbackEnabledChange 操作反馈开关回调
 * @param onNoticeDismiss 关闭原因提示回调
 * @param onAccountMenuDismiss 关闭账号操作菜单回调
 * @param onSwitchAccountClick 切换账号回调
 * @param onLogoutClick 退出登录回调
 * @param onLoginErrorDismiss 关闭登录失败提示回调
 * @param onStopSessionClick 停止语音会话回调
 * @param onSessionErrorDismiss 关闭会话错误提示回调
 * @author Joker.X
 */
@Composable
internal fun VoiceControlScreen(
    topInset: Dp = 0.dp,
    uiState: VoiceControlUiState = VoiceControlUiState.Ready,
    accountStatus: VoiceControlAccountStatus = VoiceControlAccountStatus.UNAVAILABLE,
    accessibilityStatus: VoiceControlAccessibilityStatus = VoiceControlAccessibilityStatus.DISABLED,
    privilegeStatus: VoiceControlPrivilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
    preferences: VoiceControlPreferences = VoiceControlPreferences(),
    targetApp: VoiceControlTargetApp? = null,
    targetApps: List<VoiceControlTargetApp> = emptyList(),
    primaryAction: VoiceControlPrimaryAction = VoiceControlPrimaryAction.VIEW_REASON,
    notice: VoiceControlNotice? = null,
    targetSelectorVisible: Boolean = false,
    isLoggingIn: Boolean = false,
    loginError: VoiceControlLoginError? = null,
    accountMenuVisible: Boolean = false,
    sessionPhase: VoiceControlSessionPhase = VoiceControlSessionPhase.IDLE,
    sessionError: VoiceControlSessionError? = null,
    onPrimaryClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onPipEnabledChange: (Boolean) -> Unit = {},
    onTargetAppClick: () -> Unit = {},
    onTargetAppSelected: (String) -> Unit = {},
    onTargetSelectorDismiss: () -> Unit = {},
    onManualOperateEnabledChange: (Boolean) -> Unit = {},
    onFeedbackEnabledChange: (Boolean) -> Unit = {},
    onNoticeDismiss: () -> Unit = {},
    onAccountMenuDismiss: () -> Unit = {},
    onSwitchAccountClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onLoginErrorDismiss: () -> Unit = {},
    onStopSessionClick: () -> Unit = {},
    onSessionErrorDismiss: () -> Unit = {},
) {
    AppScaffold(
        showBackIcon = false,
        contentShouldConsumePadding = true,
        useLargeTopBar = false,
        // 顶部栏由首页容器统一持有，滚动联动在容器层注册。
        nestedScrollInScaffold = false,
    ) { paddingValues ->
        when (uiState) {
            VoiceControlUiState.Loading -> PageLoading()
            VoiceControlUiState.Ready -> VoiceControlContent(
                topInset = topInset,
                contentPadding = paddingValues,
                accountStatus = accountStatus,
                accessibilityStatus = accessibilityStatus,
                privilegeStatus = privilegeStatus,
                preferences = preferences,
                targetApp = targetApp,
                primaryAction = primaryAction,
                isLoggingIn = isLoggingIn,
                sessionPhase = sessionPhase,
                onPrimaryClick = onPrimaryClick,
                onStopSessionClick = onStopSessionClick,
                onAccountClick = onAccountClick,
                onPipEnabledChange = onPipEnabledChange,
                onTargetAppClick = onTargetAppClick,
                onManualOperateEnabledChange = onManualOperateEnabledChange,
                onFeedbackEnabledChange = onFeedbackEnabledChange,
            )
        }
    }

    // 原因提示对话框：账号不可用或运行时未接入时说明缺失条件。
    notice?.let { currentNotice ->
        AppConfirmDialog(
            show = true,
            onDismissRequest = onNoticeDismiss,
            title = stringResource(R.string.voicecontrol_notice_title),
            summary = stringResource(currentNotice.summaryResId()),
            confirmText = stringResource(R.string.voicecontrol_notice_confirm),
            onConfirm = onNoticeDismiss,
            onCancel = null,
        )
    }

    // 目标应用选择器：仅在用户点击主按钮或目标应用行后展示。
    VoiceControlTargetAppPickerDialog(
        show = targetSelectorVisible,
        apps = targetApps,
        selectedPackage = preferences.targetAppPackage,
        onDismiss = onTargetSelectorDismiss,
        onPick = onTargetAppSelected,
    )

    // 账号操作菜单：已登录时提供切换账号与退出登录。
    AppListDialog(
        show = accountMenuVisible,
        items = listOf(
            AppDialogListItemData(text = stringResource(R.string.voicecontrol_account_switch)),
            AppDialogListItemData(text = stringResource(R.string.voicecontrol_account_logout)),
        ),
        onItemClick = { index ->
            when (index) {
                0 -> onSwitchAccountClick()
                1 -> onLogoutClick()
            }
        },
        onDismissRequest = onAccountMenuDismiss,
        title = stringResource(R.string.voicecontrol_account_menu_title),
        summary = stringResource(R.string.voicecontrol_account_menu_summary),
        actions = listOf(
            AppDialogAction(
                text = stringResource(CoreRes.string.action_cancel),
                onClick = onAccountMenuDismiss,
            ),
        ),
    )

    // 会话错误提示：说明采集授权或连接失败原因。
    sessionError?.let { error ->
        AppConfirmDialog(
            show = true,
            onDismissRequest = onSessionErrorDismiss,
            title = stringResource(R.string.voicecontrol_notice_title),
            summary = stringResource(error.messageResId()),
            confirmText = stringResource(R.string.voicecontrol_notice_confirm),
            onConfirm = onSessionErrorDismiss,
            onCancel = null,
        )
    }

    // 登录失败提示：说明失败原因并允许重试。
    loginError?.let { error ->
        AppConfirmDialog(
            show = true,
            onDismissRequest = onLoginErrorDismiss,
            title = stringResource(R.string.voicecontrol_login_error_title),
            summary = stringResource(error.messageResId()),
            confirmText = stringResource(R.string.voicecontrol_notice_confirm),
            onConfirm = onLoginErrorDismiss,
            onCancel = null,
        )
    }
}

/**
 * 语音操控页面业务内容。
 *
 * 按关于页主视觉与设置卡片结构组织：渐变主视觉卡片、账号行、权限设置卡片与操控设置卡片。
 * 小窗打开时成对展示目标应用与允许手动操作两行，操作反馈始终可见。
 *
 * @param topInset 首页共用顶栏高度
 * @param contentPadding 骨架提供的系统栏与顶部栏内边距
 * @param accountStatus 账号状态
 * @param accessibilityStatus 无障碍服务状态
 * @param privilegeStatus 高级权限状态
 * @param preferences 语音操控本地偏好
 * @param targetApp 当前生效的目标应用
 * @param primaryAction 主按钮动作
 * @param isLoggingIn 登录流程是否进行中
 * @param sessionPhase 语音会话阶段
 * @param onPrimaryClick 主按钮点击回调
 * @param onStopSessionClick 停止语音会话回调
 * @param onAccountClick 账号行点击回调
 * @param onPipEnabledChange 小窗打开开关回调
 * @param onTargetAppClick 目标应用行点击回调
 * @param onManualOperateEnabledChange 允许手动操作开关回调
 * @param onFeedbackEnabledChange 操作反馈开关回调
 * @author Joker.X
 */
@Composable
private fun VoiceControlContent(
    topInset: Dp,
    contentPadding: PaddingValues,
    accountStatus: VoiceControlAccountStatus,
    accessibilityStatus: VoiceControlAccessibilityStatus,
    privilegeStatus: VoiceControlPrivilegeStatus,
    preferences: VoiceControlPreferences,
    targetApp: VoiceControlTargetApp?,
    primaryAction: VoiceControlPrimaryAction,
    isLoggingIn: Boolean,
    sessionPhase: VoiceControlSessionPhase,
    onPrimaryClick: () -> Unit,
    onStopSessionClick: () -> Unit,
    onAccountClick: () -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onTargetAppClick: () -> Unit,
    onManualOperateEnabledChange: (Boolean) -> Unit,
    onFeedbackEnabledChange: (Boolean) -> Unit,
) {
    // 主视觉卡片展示的当前操控范围说明。
    val targetLabel = when {
        !preferences.pipEnabled -> stringResource(R.string.voicecontrol_hero_target_main)
        targetApp != null -> stringResource(
            R.string.voicecontrol_hero_target_pip_selected,
            targetApp.name,
        )

        else -> stringResource(R.string.voicecontrol_hero_target_pip_unselected)
    }
    // 登录或会话进行中展示等待文案，其余状态由当前动作映射。
    val actionLabel = when {
        isLoggingIn -> stringResource(R.string.voicecontrol_action_logging_in)
        sessionPhase == VoiceControlSessionPhase.PREPARING ->
            stringResource(R.string.voicecontrol_session_preparing)
        sessionPhase == VoiceControlSessionPhase.READY ->
            stringResource(R.string.voicecontrol_session_ready)
        sessionPhase == VoiceControlSessionPhase.PAUSED ->
            stringResource(R.string.voicecontrol_session_paused)
        else -> stringResource(primaryAction.labelResId())
    }
    // 会话进行中主按钮切换为停止。
    val sessionActive = sessionPhase == VoiceControlSessionPhase.PREPARING ||
        sessionPhase == VoiceControlSessionPhase.READY ||
        sessionPhase == VoiceControlSessionPhase.PAUSED

    MiuixPageLazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + topInset + SpaceVerticalMedium,
            bottom = contentPadding.calculateBottomPadding() + SpaceVerticalLarge,
        ),
        horizontalPadding = SpaceHorizontalLarge,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        animatedPageItem(key = "voicecontrol-hero") {
            VoiceControlHeroCard(
                targetLabel = targetLabel,
                actionLabel = actionLabel,
                enabled = !isLoggingIn,
                onClick = if (sessionActive) onStopSessionClick else onPrimaryClick,
            )
        }
        animatedPageItem(key = "voicecontrol-account") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup(showDividers = false) {
                    item(key = "voicecontrol-account-row") {
                        AppArrowPreference(
                            title = stringResource(R.string.voicecontrol_account_title),
                            endActions = {
                                AnimatedContent(targetState = accountStatus, label = "accountStatus") { status ->
                                    AppText(
                                        text = stringResource(status.labelResId()),
                                        level = AppTextLevel.CAPTION,
                                        color = AppColors.onSurfaceSecondary,
                                    )
                                }
                            },
                            onClick = onAccountClick,
                        )
                    }
                }
            }
        }
        animatedPageItem(key = "voicecontrol-permissions-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(R.string.voicecontrol_section_permissions))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        item(key = "voicecontrol-accessibility") {
                            AppArrowPreference(
                                title = stringResource(R.string.voicecontrol_accessibility_title),
                                summary = stringResource(R.string.voicecontrol_accessibility_summary),
                                startAction = {
                                    AppPreferenceIcon(CoreRes.drawable.ic_tabler_accessible)
                                },
                                endActions = {
                                    AnimatedContent(targetState = accessibilityStatus, label = "accessibilityStatus") { status ->
                                        AppText(
                                            text = stringResource(status.labelResId()),
                                            level = AppTextLevel.CAPTION,
                                            color = AppColors.onSurfaceSecondary,
                                        )
                                    }
                                },
                                // 无障碍授权与连接入口复用项目权限中心。
                                containerTransform = true,
                                onClick = { SystemNavigator.toPermissionCenter() },
                            )
                        }
                        item(key = "voicecontrol-privilege") {
                            AppArrowPreference(
                                title = stringResource(R.string.voicecontrol_privilege_title),
                                summary = stringResource(R.string.voicecontrol_privilege_summary),
                                startAction = {
                                    AppPreferenceIcon(CoreRes.drawable.ic_tabler_shield)
                                },
                                endActions = {
                                    AnimatedContent(targetState = privilegeStatus, label = "privilegeStatus") { status ->
                                        AppText(
                                            text = stringResource(status.labelResId()),
                                            level = AppTextLevel.CAPTION,
                                            color = AppColors.onSurfaceSecondary,
                                        )
                                    }
                                },
                                // 高级权限入口复用现有特权服务页，优先引导 Shizuku。
                                containerTransform = true,
                                onClick = { SystemNavigator.toPrivilegeService() },
                            )
                        }
                    }
                }
            }
        }
        animatedPageItem(key = "voicecontrol-settings-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(R.string.voicecontrol_section_settings))
                // 小窗打开时增减目标应用与手动操作两行，卡片高度平滑过渡。
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        item(key = "voicecontrol-pip") {
                            AppSwitchPreference(
                                title = stringResource(R.string.voicecontrol_pip_title),
                                summary = stringResource(R.string.voicecontrol_pip_summary),
                                startAction = {
                                    AppPreferenceIcon(CoreRes.drawable.ic_tabler_picture_in_picture)
                                },
                                checked = preferences.pipEnabled,
                                onCheckedChange = onPipEnabledChange,
                            )
                        }
                        animatedListItem("voicecontrol-target-app", preferences.pipEnabled) {
                            AppBasicComponent(
                                title = stringResource(R.string.voicecontrol_target_app_title),
                                enabled = preferences.pipEnabled,
                                endActions = {
                                    AnimatedContent(targetState = targetApp, label = "targetApp") { app ->
                                        if (app != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
                                            ) {
                                                AppIcon(
                                                    name = app.name,
                                                    icon = rememberAppIconByPackage(app.packageName),
                                                )
                                                AppText(
                                                    text = app.name,
                                                    level = AppTextLevel.CAPTION,
                                                    color = AppColors.onSurfaceSecondary,
                                                )
                                            }
                                        } else {
                                            AppText(
                                                text = stringResource(R.string.voicecontrol_target_app_placeholder),
                                                level = AppTextLevel.CAPTION,
                                                color = AppColors.onSurfaceSecondary,
                                            )
                                        }
                                    }
                                },
                                onClick = onTargetAppClick,
                            )
                        }
                        animatedListItem("voicecontrol-manual-operate", preferences.pipEnabled) {
                            AppSwitchPreference(
                                title = stringResource(R.string.voicecontrol_manual_operate_title),
                                enabled = preferences.pipEnabled,
                                summary = stringResource(R.string.voicecontrol_manual_operate_summary),
                                startAction = {
                                    AppPreferenceIcon(CoreRes.drawable.ic_tabler_cursor_text)
                                },
                                checked = preferences.manualOperateEnabled,
                                onCheckedChange = onManualOperateEnabledChange,
                            )
                        }
                        item(key = "voicecontrol-feedback") {
                            AppSwitchPreference(
                                title = stringResource(R.string.voicecontrol_feedback_title),
                                summary = stringResource(R.string.voicecontrol_feedback_summary),
                                startAction = {
                                    AppPreferenceIcon(CoreRes.drawable.ic_tabler_ripple)
                                },
                                checked = preferences.feedbackEnabled,
                                onCheckedChange = onFeedbackEnabledChange,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 账号状态对应的中文文案资源。
 *
 * @return 状态文案资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlAccountStatus.labelResId(): Int = when (this) {
    VoiceControlAccountStatus.UNAVAILABLE -> R.string.voicecontrol_account_unavailable
    VoiceControlAccountStatus.NOT_LOGGED_IN -> R.string.voicecontrol_account_not_logged_in
    VoiceControlAccountStatus.SIGNED_IN -> R.string.voicecontrol_account_signed_in
    VoiceControlAccountStatus.EXPIRED -> R.string.voicecontrol_account_expired
    VoiceControlAccountStatus.INELIGIBLE -> R.string.voicecontrol_account_ineligible
}

/**
 * 无障碍状态对应的文案资源。
 *
 * @return 状态文案资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlAccessibilityStatus.labelResId(): Int = when (this) {
    VoiceControlAccessibilityStatus.DISABLED -> R.string.voicecontrol_accessibility_disabled
    VoiceControlAccessibilityStatus.DISCONNECTED -> R.string.voicecontrol_accessibility_disconnected
    VoiceControlAccessibilityStatus.CONNECTED -> R.string.voicecontrol_accessibility_connected
}

/**
 * 高级权限状态对应的文案资源。
 *
 * @return 状态文案资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlPrivilegeStatus.labelResId(): Int = when (this) {
    VoiceControlPrivilegeStatus.UNAVAILABLE -> R.string.voicecontrol_privilege_unavailable
    VoiceControlPrivilegeStatus.CONNECTING -> R.string.voicecontrol_privilege_connecting
    VoiceControlPrivilegeStatus.CONNECTED -> R.string.voicecontrol_privilege_connected
}

/**
 * 主按钮动作对应的文案资源。
 *
 * @return 按钮文案资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlPrimaryAction.labelResId(): Int = when (this) {
    VoiceControlPrimaryAction.VIEW_REASON -> R.string.voicecontrol_action_view_reason
    VoiceControlPrimaryAction.LOGIN -> R.string.voicecontrol_action_login
    VoiceControlPrimaryAction.RE_LOGIN -> R.string.voicecontrol_action_relogin
    VoiceControlPrimaryAction.SWITCH_ACCOUNT -> R.string.voicecontrol_action_switch_account
    VoiceControlPrimaryAction.REQUEST_ACCESSIBILITY -> R.string.voicecontrol_action_enable_accessibility
    VoiceControlPrimaryAction.WAIT_ACCESSIBILITY -> R.string.voicecontrol_action_wait_accessibility
    VoiceControlPrimaryAction.REQUEST_PRIVILEGE -> R.string.voicecontrol_action_enable_privilege
    VoiceControlPrimaryAction.SELECT_TARGET_APP -> R.string.voicecontrol_action_select_target
    VoiceControlPrimaryAction.START -> R.string.voicecontrol_action_start
}

/**
 * 语音会话错误对应的说明文案资源。
 *
 * @return 提示说明资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlSessionError.messageResId(): Int = when (this) {
    VoiceControlSessionError.SIGN_IN_REQUIRED, VoiceControlSessionError.SIGN_IN_EXPIRED ->
        R.string.voicecontrol_session_error_sign_in
    VoiceControlSessionError.CAPTURE_DENIED -> R.string.voicecontrol_session_error_capture
    VoiceControlSessionError.PIP_UNAVAILABLE -> R.string.voicecontrol_session_error_pip_unavailable
    VoiceControlSessionError.CONNECTION_FAILED -> R.string.voicecontrol_session_error_connection
    VoiceControlSessionError.SCREEN_CAPTURE_FAILED -> R.string.voicecontrol_session_error_capture
    VoiceControlSessionError.OTHER_TASK_ACTIVE -> R.string.voicecontrol_session_error_busy
}

/**
 * 登录失败原因对应的说明文案资源。
 *
 * @return 提示说明资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlLoginError.messageResId(): Int = when (this) {
    VoiceControlLoginError.CANCELLED -> R.string.voicecontrol_login_error_cancelled
    VoiceControlLoginError.TIMEOUT -> R.string.voicecontrol_login_error_timeout
    VoiceControlLoginError.BROWSER_UNAVAILABLE -> R.string.voicecontrol_login_error_browser
    VoiceControlLoginError.PORT_UNAVAILABLE -> R.string.voicecontrol_login_error_port
    VoiceControlLoginError.NETWORK -> R.string.voicecontrol_login_error_network
    VoiceControlLoginError.EXCHANGE_FAILED -> R.string.voicecontrol_login_error_exchange
    VoiceControlLoginError.TOKEN_INVALID -> R.string.voicecontrol_login_error_token
}

/**
 * 原因提示对应的说明文案资源。
 *
 * @return 提示说明资源 ID
 * @author Joker.X
 */
@StringRes
private fun VoiceControlNotice.summaryResId(): Int = when (this) {
    VoiceControlNotice.ACCOUNT_UNAVAILABLE -> R.string.voicecontrol_notice_account_unavailable
    VoiceControlNotice.CAPTURE_UNAVAILABLE -> R.string.voicecontrol_notice_capture_unavailable
}

/**
 * 语音操控页面浅色预览：已授权且小窗展开。
 */
@ScreenPreview
@Composable
private fun VoiceControlScreenPreview() {
    AppTheme {
        VoiceControlScreen(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.CONNECTED,
            preferences = VoiceControlPreviewData.pipEnabledPreferences,
            targetApp = VoiceControlPreviewData.selectedTargetApp,
            targetApps = VoiceControlPreviewData.targetApps,
            primaryAction = VoiceControlPrimaryAction.START,
        )
    }
}

/**
 * 语音操控页面深色预览：已授权且小窗展开。
 */
@ScreenPreviewDark
@Composable
private fun VoiceControlScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        VoiceControlScreen(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.CONNECTED,
            preferences = VoiceControlPreviewData.pipEnabledPreferences,
            targetApp = VoiceControlPreviewData.selectedTargetApp,
            targetApps = VoiceControlPreviewData.targetApps,
            primaryAction = VoiceControlPrimaryAction.START,
        )
    }
}

/**
 * 语音操控页面未授权预览：客户端不可用且小窗关闭。
 */
@ScreenPreview
@Composable
private fun VoiceControlScreenUnavailablePreview() {
    AppTheme {
        VoiceControlScreen(
            accountStatus = VoiceControlAccountStatus.UNAVAILABLE,
            accessibilityStatus = VoiceControlAccessibilityStatus.DISABLED,
            privilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
            preferences = VoiceControlPreviewData.defaultPreferences,
            primaryAction = VoiceControlPrimaryAction.VIEW_REASON,
        )
    }
}
