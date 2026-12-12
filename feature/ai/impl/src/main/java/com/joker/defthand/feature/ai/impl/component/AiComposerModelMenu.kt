package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.composerModelLabel
import com.joker.defthand.feature.ai.impl.model.configDisplayName
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition

/**
 * 操作行内的模型选择菜单。
 *
 * 以模型名称为触发体，点击展开本地与云端模型分组，底部保留「管理模型」入口。
 *
 * @param contract 输入胶囊契约
 * @param expanded 菜单是否展开
 * @param onExpandedChange 菜单展开状态变更回调
 * @author Joker.X
 */
@Composable
internal fun AiComposerModelMenu(
    contract: AiComposerContract,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val settings by contract.settings.collectAsStateWithLifecycle()
    val localModelName by contract.localModelName.collectAsStateWithLifecycle()
    val localModels by contract.installedLocalModels.collectAsStateWithLifecycle()
    val providerConfigs by contract.providerConfigs.collectAsStateWithLifecycle()
    val selectedConfigId by contract.selectedProviderConfigId.collectAsStateWithLifecycle()
    // 未配置任何供应商时展示的兜底文案。
    val unconfigured = stringResource(AiRes.string.ai_model_unconfigured)
    // 当前选中的供应商配置。
    val activeConfig = providerConfigs.firstOrNull { config -> config.configId == selectedConfigId }
    // 标签只显示当前生效的模型名称，未配置时回落兜底文案。
    val label = composerModelLabel(
        useLocalModel = settings.useLocalModel,
        localModelName = localModelName,
        providerConfig = activeConfig,
        unconfiguredText = unconfigured,
    )
    Box {
        // 与操作行其它按钮同色：次级容器底，宽度由模型名撑开，
        // 宽度超过高度时圆角按高度取半，自动呈软胶囊形态。
        ComposerButtonSurface(
            onClick = { onExpandedChange(true) },
            enabled = true,
            onLongClick = null,
            container = AppColors.secondaryContainer,
            modifier = Modifier.widthIn(max = 160.dp),
        ) {
            AppText(
                text = label,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = SpaceHorizontalSmall),
            )
        }
        // 与对话页共用同一个模型选择弹层。
        AiModelPickerPopup(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            settings = settings,
            localModels = localModels,
            providerConfigs = providerConfigs,
            selectedConfigId = selectedConfigId,
            unconfiguredText = unconfigured,
            onSelectLocalModel = contract::onSelectLocalModel,
            onSelectProviderConfig = contract::onSelectProviderConfig,
        )
    }
}

/**
 * 模型选择弹层内容。
 *
 * 本地模型、云端供应商与「管理模型」入口按分组展示，供对话输入栏和设置页复用；
 * 调用方负责提供锚点与展开状态，弹层自身只负责渲染分组和转发选择。
 *
 * @param expanded 是否展开
 * @param onExpandedChange 展开状态变更回调
 * @param settings 当前 AI 设置
 * @param localModels 已安装的端侧模型
 * @param providerConfigs 已启用的云端供应商配置
 * @param selectedConfigId 当前选中的供应商配置标识
 * @param unconfiguredText 未配置供应商时的兜底文案
 * @param alignment 弹层相对锚点的对齐方式
 * @param showManageEntry 是否展示「管理模型」入口；设置页已在该行提供入口，可关闭
 * @param onSelectLocalModel 选择端侧模型
 * @param onSelectProviderConfig 选择云端供应商
 * @author Joker.X
 */
@Composable
internal fun AiModelPickerPopup(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    settings: AiSettingsUiState,
    localModels: List<LocalModel>,
    providerConfigs: List<AiProviderConfig>,
    selectedConfigId: String,
    unconfiguredText: String,
    alignment: AppPopupAlignment = AppPopupAlignment.BOTTOM_END,
    showManageEntry: Boolean = true,
    onSelectLocalModel: (String) -> Unit,
    onSelectProviderConfig: (String) -> Unit,
) {
    // 分组菜单项：本地模型 / 云端模型 / 管理入口，空分组不展示。
    val groups: List<List<AppDropdownItem>> = buildList {
        add(
            localModels.map { model ->
                val selected = settings.useLocalModel && settings.selectedLocalModelId == model.id
                AppDropdownItem(
                    text = model.displayName,
                    selected = selected,
                    // 本地模型与云端配置用设备、服务端图标区分，管理入口用调节图标。
                    icon = { iconModifier ->
                        CommonIcon(
                            painter = painterResource(AiImplRes.drawable.ic_tabler_device_mobile),
                            contentDescription = null,
                            modifier = iconModifier,
                            size = null,
                            tint = if (selected) AppColors.primary else AppColors.onSurfaceVariantSummary,
                        )
                    },
                    onClick = {
                        onSelectLocalModel(model.id)
                        onExpandedChange(false)
                    },
                )
            },
        )
        add(
            providerConfigs.map { config ->
                val selected = !settings.useLocalModel && selectedConfigId == config.configId
                AppDropdownItem(
                    text = config.configDisplayName(unconfiguredText),
                    selected = selected,
                    icon = { iconModifier ->
                        CommonIcon(
                            painter = painterResource(AiImplRes.drawable.ic_tabler_server),
                            contentDescription = null,
                            modifier = iconModifier,
                            size = null,
                            tint = if (selected) AppColors.primary else AppColors.onSurfaceVariantSummary,
                        )
                    },
                    onClick = {
                        onSelectProviderConfig(config.configId)
                        onExpandedChange(false)
                    },
                )
            },
        )
        if (showManageEntry) {
            add(
                listOf(
                    AppDropdownItem(
                        text = stringResource(AiRes.string.ai_model_manage),
                        icon = { iconModifier ->
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
                                contentDescription = null,
                                modifier = iconModifier,
                                size = null,
                                tint = AppColors.onSurfaceVariantSummary,
                            )
                        },
                        onClick = {
                            onExpandedChange(false)
                            AiNavigator.toModels()
                        },
                    ),
                ),
            )
        }
    }.filter { it.isNotEmpty() }

    // 向上展开并右对齐锚点，避免被键盘或底部栏遮挡。
    AppListPopup(
        show = expanded,
        onDismissRequest = { onExpandedChange(false) },
        position = AppPopupPosition.CONTEXT_MENU,
        alignment = alignment,
        groups = groups.map { items -> AppDropdownGroup(items = items) },
    )
}

/**
 * 模型选择入口浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerModelMenuPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiComposerModelMenu(
                contract = AiChatPreviewComposerContract(),
                expanded = false,
                onExpandedChange = {},
            )
        }
    }
}
