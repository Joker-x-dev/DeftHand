package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.CenterBox
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSkillDetailDialog
import com.joker.defthand.feature.ai.impl.component.AiSkillImportReplaceDialog
import com.joker.defthand.feature.ai.impl.component.AiSkillInstallDialog
import com.joker.defthand.feature.ai.impl.component.AiSkillRow
import com.joker.defthand.feature.ai.impl.component.AiSkillUninstallDialog
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.preview.AiSkillPreviewData
import com.joker.defthand.feature.ai.impl.state.AiSkillsUiState
import com.joker.defthand.feature.ai.impl.state.SkillInstallSheetState
import com.joker.defthand.feature.ai.impl.state.SkillZipImportState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSkillsViewModel
import io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import com.joker.defthand.feature.ai.impl.model.AiSkillCandidateItem
import com.joker.defthand.feature.ai.impl.model.PendingSkillImportReplacement
import com.joker.defthand.feature.ai.impl.model.AiSkillNotice
import com.joker.defthand.feature.ai.impl.model.AiSkillDetail
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup

/**
 * 本地技能包文件选择器接受的 MIME 类型。
 *
 * 系统文件选择器按声明类型过滤，ZIP 在不同来源下上报的 MIME 不一致，
 * 因此同时声明两种常见取值；最终格式仍由安装器的压缩包检查判定。
 */
private val SkillZipMimeTypes = arrayOf(
    "application/zip",
    "application/x-zip-compressed",
)

/**
 * 技能列表页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSkillsRoute(
    viewModel: AiSkillsViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪、空列表或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 技能条目，安装技能在前。
    val skills by viewModel.skills.collectAsState()
    // 当前打开的技能详情。
    val detail by viewModel.detail.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()
    // 安装弹层是否展示。
    val installVisible by viewModel.installVisible.collectAsState()
    // 安装弹层中填写的仓库地址。
    val repositoryInput by viewModel.repositoryInput.collectAsState()
    // 安装弹层当前阶段。
    val installState by viewModel.installState.collectAsState()
    // 等待确认覆盖的候选技能。
    val pendingReplace by viewModel.pendingReplace.collectAsState()
    // 等待确认卸载的技能。
    val pendingUninstall by viewModel.pendingUninstall.collectAsState()
    // 本地技能包导入状态。
    val zipImportState by viewModel.zipImportState.collectAsState()
    // 等待确认覆盖的本地导入。
    val pendingImportReplacement by viewModel.pendingImportReplacement.collectAsState()

    // 系统文件选择器：只在选中文件后把 URI 交给 ViewModel，页面不读取文件内容。
    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onImportZip(uri.toString())
    }

    AiSkillsScreen(
        uiState = uiState,
        skills = skills,
        detail = detail,
        notice = notice,
        installVisible = installVisible,
        repositoryInput = repositoryInput,
        installState = installState,
        pendingReplace = pendingReplace,
        pendingUninstall = pendingUninstall,
        zipImportState = zipImportState,
        pendingImportReplacement = pendingImportReplacement,
        onRetry = viewModel::onRetry,
        onEnabledChange = viewModel::onSkillEnabledChange,
        onSkillClick = viewModel::onSkillClick,
        onDetailDismiss = viewModel::onDetailDismiss,
        onUninstallRequest = viewModel::onUninstallRequest,
        onUninstallConfirm = viewModel::onUninstallConfirm,
        onUninstallCancel = viewModel::onUninstallCancel,
        onInstallClick = viewModel::onInstallClick,
        onInstallDismiss = viewModel::onInstallDismiss,
        onRepositoryInputChange = viewModel::onRepositoryInputChange,
        onInspect = viewModel::onInspect,
        onCandidateInstall = viewModel::onCandidateInstall,
        onReplaceConfirm = viewModel::onReplaceConfirm,
        onReplaceCancel = viewModel::onReplaceCancel,
        onImportZipClick = { zipPicker.launch(SkillZipMimeTypes) },
        onImportReplaceConfirm = viewModel::onImportReplaceConfirm,
        onImportReplaceCancel = viewModel::onImportReplaceCancel,
        onNoticeConsumed = viewModel::onNoticeConsumed,
    )
}

/**
 * 技能列表页骨架。
 *
 * 阶段分支只由 [uiState] 驱动；技能条目、详情弹层、安装弹层与卸载确认都是独立业务状态。
 * 操作结果通过 Snackbar 提示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param skills 技能条目
 * @param detail 当前打开的技能详情
 * @param notice 操作结果提示
 * @param installVisible 安装弹层是否展示
 * @param repositoryInput 安装弹层中填写的仓库地址
 * @param installState 安装弹层阶段
 * @param pendingReplace 等待确认覆盖的候选技能
 * @param pendingUninstall 等待确认卸载的技能
 * @param zipImportState 本地技能包导入状态
 * @param pendingImportReplacement 等待确认覆盖的本地导入
 * @param onRetry 读取失败后的重试回调
 * @param onEnabledChange 技能启停回调
 * @param onSkillClick 打开技能详情回调
 * @param onDetailDismiss 关闭技能详情回调
 * @param onUninstallRequest 请求卸载回调
 * @param onUninstallConfirm 确认卸载回调
 * @param onUninstallCancel 取消卸载回调
 * @param onInstallClick 打开安装弹层回调
 * @param onInstallDismiss 关闭安装弹层回调
 * @param onRepositoryInputChange 仓库地址输入回调
 * @param onInspect 检查仓库回调
 * @param onCandidateInstall 安装选中候选回调
 * @param onReplaceConfirm 确认覆盖回调
 * @param onReplaceCancel 放弃覆盖回调
 * @param onImportZipClick 打开本地技能包选择器回调
 * @param onImportReplaceConfirm 确认覆盖本地导入回调
 * @param onImportReplaceCancel 放弃覆盖本地导入回调
 * @param onNoticeConsumed 消费提示回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillsScreen(
    uiState: AiSkillsUiState = AiSkillsUiState.Loading,
    skills: List<AiSkillItem> = emptyList(),
    detail: AiSkillDetail? = null,
    notice: AiSkillNotice? = null,
    installVisible: Boolean = false,
    repositoryInput: String = "",
    installState: SkillInstallSheetState = SkillInstallSheetState.Idle,
    pendingReplace: AiSkillCandidateItem? = null,
    pendingUninstall: AiSkillItem? = null,
    zipImportState: SkillZipImportState = SkillZipImportState.Idle,
    pendingImportReplacement: PendingSkillImportReplacement? = null,
    onRetry: () -> Unit = {},
    onEnabledChange: (AiSkillItem, Boolean) -> Unit = { _, _ -> },
    onSkillClick: (AiSkillItem) -> Unit = {},
    onDetailDismiss: () -> Unit = {},
    onUninstallRequest: (AiSkillItem) -> Unit = {},
    onUninstallConfirm: () -> Unit = {},
    onUninstallCancel: () -> Unit = {},
    onInstallClick: () -> Unit = {},
    onInstallDismiss: () -> Unit = {},
    onRepositoryInputChange: (String) -> Unit = {},
    onInspect: () -> Unit = {},
    onCandidateInstall: (AiSkillCandidateItem) -> Unit = {},
    onReplaceConfirm: () -> Unit = {},
    onReplaceCancel: () -> Unit = {},
    onImportZipClick: () -> Unit = {},
    onImportReplaceConfirm: () -> Unit = {},
    onImportReplaceCancel: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
) {
    // 本地导入进行中时禁用全部安装入口，避免两个事务同时改动技能目录。
    val importRunning = zipImportState == SkillZipImportState.Running
    val snackbarHostState = remember { SnackbarHostState() }
    // 提示文案在组合阶段解析，失败原因来自技能引擎，成功提示使用页面资源。
    val noticeMessage = when (notice) {
        null -> null
        AiSkillNotice.Installed -> stringResource(AiImplRes.string.ai_skills_notice_installed)
        AiSkillNotice.Uninstalled -> stringResource(AiImplRes.string.ai_skills_notice_uninstalled)
        is AiSkillNotice.Failed -> stringResource(
            AiImplRes.string.ai_skills_notice_failed,
            notice.message,
        )
    }
    LaunchedEffect(notice, noticeMessage) {
        if (notice != null && noticeMessage != null) {
            snackbarHostState.showSnackbar(noticeMessage)
            onNoticeConsumed()
        }
    }

    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_skills_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        snackbarHostState = snackbarHostState,
        topBarActions = {
            if (importRunning) {
                // 导入进行中：安装入口暂时收起，顶部改为进行态指示，导入结束后恢复菜单。
                InfiniteProgressIndicator()
            } else {
                // 安装入口收进顶部栏动作菜单，列表首屏直接展示已安装与内置技能。
                val installMenu = AppDropdownGroup(
                    items = listOf(
                        AppDropdownItem(
                            text = stringResource(AiImplRes.string.ai_skills_install),
                            icon = { iconModifier ->
                                AppMenuIcon(AiImplRes.drawable.ic_tabler_world, iconModifier)
                            },
                            onClick = onInstallClick,
                        ),
                        AppDropdownItem(
                            text = stringResource(AiImplRes.string.ai_skills_import_zip),
                            icon = { iconModifier ->
                                AppMenuIcon(CoreRes.drawable.ic_tabler_file, iconModifier)
                            },
                            onClick = onImportZipClick,
                        ),
                    ),
                )
                AppIconDropdownMenu(group = installMenu) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                        contentDescription = stringResource(AiImplRes.string.ai_skills_install_entry),
                    )
                }
            }
        },
    ) { paddingValues ->
        when (uiState) {
            AiSkillsUiState.Loading -> PageLoading()
            AiSkillsUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiSkillsUiState.Empty -> CenterBox(modifier = Modifier.padding(paddingValues)) {
                EmptyData()
            }

            AiSkillsUiState.Success -> AiSkillsContent(
                contentPadding = paddingValues,
                skills = skills,
                onEnabledChange = onEnabledChange,
                onSkillClick = onSkillClick,
            )
        }
    }

    AiSkillDetailDialog(
        detail = detail,
        onDismiss = onDetailDismiss,
        onUninstallRequest = onUninstallRequest,
    )
    AiSkillInstallDialog(
        show = installVisible,
        repositoryInput = repositoryInput,
        state = installState,
        pendingReplace = pendingReplace,
        onRepositoryInputChange = onRepositoryInputChange,
        onInspect = onInspect,
        onInstall = onCandidateInstall,
        onReplaceConfirm = onReplaceConfirm,
        onReplaceCancel = onReplaceCancel,
        onDismiss = onInstallDismiss,
    )
    AiSkillUninstallDialog(
        skill = pendingUninstall,
        onConfirm = onUninstallConfirm,
        onDismiss = onUninstallCancel,
    )
    AiSkillImportReplaceDialog(
        pending = pendingImportReplacement,
        onConfirm = onImportReplaceConfirm,
        onDismiss = onImportReplaceCancel,
    )
}

/**
 * 技能列表内容。
 *
 * 页面自上而下是「已安装技能」「内置技能」两个区块：安装技能由用户自行管理排在前面，
 * 内置技能随应用发布只能启停；安装入口由顶部栏动作菜单承载。
 *
 * @param contentPadding 页面安全区边距
 * @param skills 技能条目
 * @param onEnabledChange 技能启停回调
 * @param onSkillClick 打开技能详情回调
 * @author Joker.X
 */
@Composable
private fun AiSkillsContent(
    contentPadding: PaddingValues,
    skills: List<AiSkillItem>,
    onEnabledChange: (AiSkillItem, Boolean) -> Unit,
    onSkillClick: (AiSkillItem) -> Unit,
) {
    // 安装技能由用户自行管理，排在前面。
    val installed = skills.filter { skill -> skill.installed }
    val installedIds = installed.map { it.id }
    // 内置技能随应用发布，只能启停，不能卸载。
    val builtin = skills.filterNot { skill -> skill.installed }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        animatedPageItem(key = "skills-installed-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_skills_section_installed))
                AppCard {
                    AnimatedContent(
                        targetState = installed,
                        contentKey = { rows -> rows.map { it.id } },
                        label = "installed-skills",
                    ) { rows ->
                        val active = rows.map { it.id } == installedIds
                        if (rows.isEmpty()) {
                            EmptyData(
                                modifier = Modifier.height(EmptyCardHeight),
                                message = AiImplRes.string.ai_skills_installed_empty,
                                subtitle = null,
                            )
                        } else {
                            // 安装技能同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
                            AppListGroup {
                                rows.forEach { skill ->
                                    item(key = skill.id) {
                                        AiSkillRow(
                                            skill = skill,
                                            enabled = active,
                                            onEnabledChange = { enabled -> onEnabledChange(skill, enabled) },
                                            onClick = { onSkillClick(skill) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        animatedPageItem(key = "skills-builtin-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_skills_section_builtin))
                AppCard {
                    // 内置技能同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
                    AppListGroup {
                        builtin.forEach { skill ->
                            item(key = skill.id) {
                                AiSkillRow(
                                    skill = skill,
                                    onEnabledChange = { enabled -> onEnabledChange(skill, enabled) },
                                    onClick = { onSkillClick(skill) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 技能列表页浅色预览。
 *
 * 直接调用 Screen 并注入静态数据，不创建 ViewModel、不触发技能目录读取。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSkillsScreenPreview() {
    AppTheme {
        AiSkillsScreen(
            uiState = AiSkillsUiState.Success,
            skills = AiSkillPreviewData.skills,
        )
    }
}

/**
 * 技能列表页深色预览，同时展示本地导入进行中的形态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSkillsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSkillsScreen(
            uiState = AiSkillsUiState.Success,
            skills = listOf(AiSkillPreviewData.builtin),
            zipImportState = SkillZipImportState.Running,
        )
    }
}
