package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.adaptive.bp
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.ModelCard
import com.joker.defthand.feature.ai.impl.component.ModelCardAction
import com.joker.defthand.feature.ai.impl.model.ProviderProfile
import com.joker.defthand.feature.ai.impl.model.configDisplayName
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.state.ProviderConfigUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderConfigViewModel
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.FloatingActionButtonDefaults

/**
 * 云端模型标签页路由入口。
 *
 * 标签页自行托管 [ProviderConfigViewModel]，逐项收集页面阶段与业务状态后交给
 * [ProviderConfigTabScreen] 渲染；配置读写经 ViewModel 访问仓库，新增与编辑跳转到供应商表单页。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel 云端模型标签页 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ProviderConfigTabRoute(
    contentPadding: PaddingValues,
    viewModel: ProviderConfigViewModel = hiltViewModel(),
) {
    // 页面阶段：读取配置中 / 已就绪 / 读取失败 / 尚无配置。
    val uiState by viewModel.uiState.collectAsState()
    // 已保存的供应商配置列表。
    val configs by viewModel.configs.collectAsState()
    ProviderConfigTabScreen(
        contentPadding = contentPadding,
        uiState = uiState,
        configs = configs,
        onRetry = viewModel::onRetry,
        // 供应商选择面板由全局底部面板宿主渲染；选中目录项后关闭面板，再进入表单页。
        onAddClick = {
            AppBottomSheetState.showContent(
                content = {
                    ProviderPickerContent(
                        profiles = viewModel.providers,
                        onProviderPicked = { profileId ->
                            AppBottomSheetState.hide()
                            AiNavigator.toProviderEditor(providerId = profileId)
                        },
                    )
                },
                title = AppBottomSheetState.resolveString(AiImplRes.string.ai_provider_pick_title),
                onDismissRequest = { AppBottomSheetState.hide() },
            )
        },
        onDeleteConfig = viewModel::onDeleteConfig,
        // 编辑跳转由页面数据直接构造参数，不经过 ViewModel。
        onEditConfig = { configId -> AiNavigator.toProviderEditor(configId = configId) },
    )
}

/**
 * 云端模型标签页骨架。
 *
 * 阶段分支只决定列表区域展示的内容；加载中、读取失败与尚无配置都在本层处理，成功布局交给
 * [ProviderConfigListContent]。右下角悬浮按钮打开供应商选择弹层。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面阶段
 * @param configs 已保存的配置列表
 * @param onRetry 读取失败后的重试回调
 * @param onAddClick 打开供应商选择弹层回调
 * @param onDeleteConfig 删除配置回调
 * @param onEditConfig 编辑配置回调
 * @author Joker.X
 */
@Composable
internal fun ProviderConfigTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    uiState: ProviderConfigUiState = ProviderConfigUiState.Loading,
    configs: List<AiProviderConfig> = emptyList(),
    onRetry: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onDeleteConfig: (String) -> Unit = {},
    onEditConfig: (String) -> Unit = {},
) {
    AppBox(fillMaxSize = true) {
        when (uiState) {
            ProviderConfigUiState.Loading -> PageLoading()
            ProviderConfigUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_provider_load_failed,
                subtitle = null,
                onRetryClick = onRetry,
            )

            ProviderConfigUiState.Empty -> EmptyData(
                message = AiImplRes.string.ai_provider_empty,
                subtitle = null,
                retryButtonText = AiImplRes.string.ai_provider_add,
                onRetryClick = onAddClick,
            )

            ProviderConfigUiState.Success -> ProviderConfigListContent(
                contentPadding = contentPadding,
                configs = configs,
                onDeleteConfig = onDeleteConfig,
                onEditConfig = onEditConfig,
            )
        }
        // 读取失败时只提供重试，其余阶段都可以新增配置。
        if (uiState != ProviderConfigUiState.Error) {
            // 悬浮按钮按页面底部安全区抬升，避免被系统导航条遮挡。
            AppBox(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = SpacePaddingLarge,
                        bottom = bottomSafeArea() + SpacePaddingLarge,
                    ),
                fillMaxWidth = false,
            ) {
                FloatingActionButton(onClick = onAddClick) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                        contentDescription = stringResource(AiImplRes.string.ai_provider_add),
                        tint = AppColors.onPrimary,
                    )
                }
            }
        }
    }
}

/**
 * 已配置供应商列表内容。
 *
 * 逐条展示名称、接口地址与格式摘要，列表只做展示；卡片底部为删除与编辑操作。
 *
 * @param contentPadding 页面安全区边距
 * @param configs 已保存的配置列表
 * @param onDeleteConfig 删除配置回调
 * @param onEditConfig 编辑配置回调
 * @author Joker.X
 */
@Composable
private fun ProviderConfigListContent(
    contentPadding: PaddingValues,
    configs: List<AiProviderConfig>,
    onDeleteConfig: (String) -> Unit,
    onEditConfig: (String) -> Unit,
) {
    // 自定义配置在缺少用户命名时作为兜底名称。
    val customName = stringResource(AiImplRes.string.ai_provider_custom)
    // 悬浮按钮占据的底部高度：按钮最短高度加外边距，列表末项不被遮挡。
    val floatingActionReservedSpace = FloatingActionButtonDefaults.MinHeight + SpacePaddingLarge
    // 宽窗口加宽页面左右内边距，避免卡片在平板上横向拉得过长。
    val horizontalPadding = bp(
        xs = SpaceHorizontalMedium,
        sm = SpaceHorizontalMedium,
        md = SpaceHorizontalXLarge,
        lg = SpaceHorizontalXLarge,
    )
    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        pagePadding = PaddingValues(bottom = floatingActionReservedSpace),
        horizontalPadding = horizontalPadding,
        bottomSafeArea = false,
    ) {
        itemsIndexed(configs, key = { _, config -> config.configId }) { index, config ->
            AppColumn(modifier = Modifier.animateItem()) {
                if (index == 0) {
                    AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_provider_section_provider))
                }
                ModelCard(
                    title = config.configDisplayName(customName),
                    statusText = "${apiProtocolLabel(config.effectiveProtocolFor(null))} · ${config.baseUrl}",
                    description = providerCardDescription(config),
                    leadingAction = ModelCardAction(
                        icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                        label = stringResource(AiImplRes.string.ai_provider_delete),
                        onClick = { onDeleteConfig(config.configId) },
                    ),
                    primaryAction = ModelCardAction(
                        icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                        label = stringResource(AiImplRes.string.ai_provider_edit),
                        onClick = { onEditConfig(config.configId) },
                    ),
                )
            }
        }
    }
}

/**
 * 供应商卡片展开后的说明文本。
 *
 * 折叠态展示接口格式与地址，展开后补充模型与上下文窗口。
 *
 * @param config 供应商配置
 * @return 模型与上下文窗口的组合说明
 * @author Joker.X
 */
@Composable
private fun providerCardDescription(config: AiProviderConfig): String {
    val active = config.activeModel
    val model = (active?.modelId?.takeIf { it.isNotBlank() } ?: config.model)
        .ifBlank { stringResource(AiImplRes.string.ai_provider_model_unset) }
    val contextWindow = active?.effectiveContextWindow ?: config.contextWindow
    return if (contextWindow == null) {
        model
    } else {
        "$model · $contextWindow"
    }
}

/**
 * 供应商选择弹层内容。
 *
 * 独立成组件以便在设计期预览，不依赖弹层宿主。
 *
 * @param profiles 可选供应商目录
 * @param onProviderPicked 选中目录项回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ProviderPickerContent(
    profiles: List<ProviderProfile>,
    onProviderPicked: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier) {
        items(profiles, key = { profile -> profile.id }) { profile ->
            AppBasicComponent(
                modifier = Modifier.animateItem(),
                title = profile.name,
                summary = if (profile.isCustom) {
                    stringResource(AiImplRes.string.ai_provider_custom_summary)
                } else {
                    apiProtocolLabel(profile.protocol)
                },
                // 自定义供应商与内置目录区分图标：自定义走设置语义，内置走服务端语义。
                startAction = {
                    AppPreferenceIcon(
                        if (profile.isCustom) {
                            CoreRes.drawable.ic_tabler_adjustments_horizontal
                        } else {
                            AiImplRes.drawable.ic_tabler_server
                        },
                    )
                },
                onClick = { onProviderPicked(profile.id) },
            )
        }
        item {
            Spacer(modifier = Modifier.height(sheetBottomSpace() + SpaceVerticalMedium))
        }
    }
}

/**
 * 预览用已配置供应商列表。
 *
 * 覆盖 OpenAI Responses、Anthropic Messages 与自定义配置，用于检查卡片布局、协议摘要与操作区。
 *
 * @author Joker.X
 */
internal val previewProviderConfigs: List<AiProviderConfig> = listOf(
    AiProviderConfig(
        configId = "preview-deepseek",
        providerId = "builtin-deepseek",
        providerName = "DeepSeek",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.DEEPSEEK,
        baseUrl = "https://api.deepseek.com",
        apiKey = "sk-preview",
        model = "deepseek-chat",
        contextWindow = 131072,
    ),
    AiProviderConfig(
        configId = "preview-anthropic",
        providerId = "builtin-anthropic",
        providerName = "Anthropic",
        providerType = ProviderTypes.ANTHROPIC,
        providerSourceType = ProviderSourceTypes.ANTHROPIC,
        baseUrl = "https://api.anthropic.com",
        apiKey = "sk-preview",
        model = "claude-sonnet-4",
    ),
    AiProviderConfig(
        configId = "preview-custom",
        providerName = "Custom gateway",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.CUSTOM,
        baseUrl = "https://llm.example.com/v1",
        apiKey = "sk-preview",
        model = "",
    ),
)

/**
 * 预览用供应商目录。
 *
 * 首项为自定义配置，其余为内置服务商目录的代表项。
 *
 * @author Joker.X
 */
internal fun previewProviderProfiles(customName: String): List<ProviderProfile> =
    providerProfiles(customName).filter { profile ->
        profile.isCustom || profile.id in setOf(
            "builtin-openai",
            "builtin-anthropic",
            "builtin-gemini",
            "builtin-xai",
        )
    }

/** 预览用供应商目录，自定义项标题使用英文默认资源。 */
internal val previewProviderProfiles: List<ProviderProfile> = previewProviderProfiles("Custom configuration")

/**
 * 云端模型列表浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun ProviderConfigListPreview() {
    AppTheme {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_tab)) {
            ProviderConfigTabScreen(
                uiState = ProviderConfigUiState.Success,
                configs = previewProviderConfigs,
            )
        }
    }
}

/**
 * 云端模型列表深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ProviderConfigListPreviewDark() {
    AppTheme(darkTheme = true) {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_tab)) {
            ProviderConfigTabScreen(
                uiState = ProviderConfigUiState.Success,
                configs = previewProviderConfigs,
            )
        }
    }
}

/**
 * 尚无配置的浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun ProviderConfigEmptyPreview() {
    AppTheme {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_tab)) {
            ProviderConfigTabScreen(
                uiState = ProviderConfigUiState.Empty,
            )
        }
    }
}

/**
 * 尚无配置的深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ProviderConfigEmptyPreviewDark() {
    AppTheme(darkTheme = true) {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_tab)) {
            ProviderConfigTabScreen(
                uiState = ProviderConfigUiState.Empty,
            )
        }
    }
}

/**
 * 供应商选择弹层内容浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun ProviderPickerContentPreview() {
    AppTheme {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_pick_title)) {
            ProviderPickerContent(
                profiles = previewProviderProfiles,
                onProviderPicked = {},
            )
        }
    }
}

/**
 * 供应商选择弹层内容深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ProviderPickerContentPreviewDark() {
    AppTheme(darkTheme = true) {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_pick_title)) {
            ProviderPickerContent(
                profiles = previewProviderProfiles,
                onProviderPicked = {},
            )
        }
    }
}

/** 中文供应商列表浅色预览，检查默认语言资源下的完整中文界面。 */
@Preview(name = "Phone (zh-CN)", showBackground = true, device = Devices.PHONE, locale = "zh-rCN")
@Composable
private fun ProviderConfigListPreviewZh() {
    AppTheme {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_tab)) {
            ProviderConfigTabScreen(
                uiState = ProviderConfigUiState.Success,
                configs = previewProviderConfigs,
            )
        }
    }
}

/** 中文供应商选择弹层浅色预览。 */
@Preview(name = "Phone (zh-CN)", showBackground = true, device = Devices.PHONE, locale = "zh-rCN")
@Composable
private fun ProviderPickerContentPreviewZh() {
    AppTheme {
        AppScaffold(titleText = stringResource(AiImplRes.string.ai_provider_pick_title)) {
            ProviderPickerContent(
                profiles = previewProviderProfiles(stringResource(AiImplRes.string.ai_provider_custom)),
                onProviderPicked = {},
            )
        }
    }
}
