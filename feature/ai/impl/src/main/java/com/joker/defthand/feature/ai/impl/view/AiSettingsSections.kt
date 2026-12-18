package com.joker.defthand.feature.ai.impl.view

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeXSmall
import com.joker.defthand.core.designsystem.theme.SizeIconBadge
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiSettingsCurrentModel
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 模型管理分组：固定入口，标题始终为「模型管理」，摘要展示当前选中的模型。
 *
 * 整行进入模型管理页；行内底部通过 [switchContent] 提供「切换模型」操作，位置与工具列表的
 * 权限操作一致。端侧模型额外提供性能调节入口。
 *
 * @param current 当前模型摘要
 * @param onManage 打开模型管理
 * @param onTune 打开端侧模型性能调节
 * @param switchContent 行内「切换模型」操作，由调用方注入弹层锚点
 * @author Joker.X
 */
@Composable
internal fun AiSettingsModelCard(
    current: AiSettingsCurrentModel,
    onManage: () -> Unit,
    onTune: () -> Unit,
    switchContent: @Composable () -> Unit = {},
) {
    // 当前模型说明：来源 + 模型名；空状态回落未选择文案。
    val modelSummary = listOf(current.sourceLabel, current.name)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { stringResource(AiRes.string.ai_settings_model_none) }
    // 行数随云端/端侧切换增减，卡片高度由 animateContentSize 过渡，与项目其它设置卡片一致。
    AppCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        AppListGroup {
            item {
                // 主行进入模型管理，行内底部保留切换模型操作。
                AppRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onManage)
                        .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppPreferenceIcon(AiImplRes.drawable.ic_tabler_cpu_2)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = SpaceHorizontalMedium),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                    ) {
                        AppText(
                            text = stringResource(AiRes.string.ai_settings_model_management),
                            level = AppTextLevel.BODY,
                            color = AppColors.onSurface,
                        )
                        AppText(
                            text = modelSummary,
                            level = AppTextLevel.SECONDARY,
                            color = AppColors.onSurfaceContainerVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        switchContent()
                    }
                    CommonIcon(
                        resId = CoreRes.drawable.ic_tabler_chevron_right,
                        size = SizeIconEntry,
                        tint = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
            if (current.localModel != null) {
                item {
                    AppArrowPreference(
                        title = stringResource(AiRes.string.ai_model_tune),
                        summary = stringResource(AiRes.string.ai_settings_model_tune_summary),
                        startAction = {
                            AppPreferenceIcon(CoreRes.drawable.ic_tabler_adjustments_horizontal)
                        },
                        onClick = onTune,
                    )
                }
            }
        }
    }
}

/**
 * 行内「切换模型」操作。
 *
 * 样式与工具列表底部的权限操作一致：主色小字 + 箭头，仅占用文字宽度。
 * 点击由调用方展开模型选择弹层。
 *
 * @param onClick 打开模型选择弹层
 * @author Joker.X
 */
@Composable
internal fun AiSettingsModelSwitchAction(onClick: () -> Unit) {
    AppRow(
        modifier = Modifier
            .clip(ShapeXSmall)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = SpaceVerticalXSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
    ) {
        AppText(
            text = stringResource(AiRes.string.ai_settings_switch_model),
            level = AppTextLevel.CAPTION,
            color = AppColors.primary,
        )
        CommonIcon(
            resId = CoreRes.drawable.ic_tabler_chevron_right,
            size = SizeIconBadge,
            tint = AppColors.primary,
        )
    }
}

/**
 * 对话行为分组：推荐回复、会话标题、推理默认值与上下文管理。
 *
 * 组内按使用频率排列，开关直接改变行为，标题与记忆入口为二级页面跳转。
 * 五类设置同属对话行为，保持一张卡片，行间分隔线由 COUI 列表分组绘制。
 *
 * @param replySuggestionEnabled 是否启用推荐回复
 * @param thinkingDefault 端侧模型统一深度思考开关；同时作为新建云端配置的默认值
 * @param autoCompactionDefault 新建配置是否默认开启自动压缩
 * @param onReplySuggestionEnabledChange 推荐回复开关回调
 * @param onThinkingDefaultChange 深度思考默认值回调
 * @param onAutoCompactionDefaultChange 自动压缩默认值回调
 * @author Joker.X
 */
@Composable
internal fun AiSettingsConversationCard(
    replySuggestionEnabled: Boolean,
    thinkingDefault: Boolean,
    autoCompactionDefault: Boolean,
    onReplySuggestionEnabledChange: (Boolean) -> Unit,
    onThinkingDefaultChange: (Boolean) -> Unit,
    onAutoCompactionDefaultChange: (Boolean) -> Unit,
) {
    AppCard {
        AppListGroup {
            item {
                // 推荐回复独立开关：关闭后不发起轻量生成请求，对话尾部也不再出现任何推荐入口。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_settings_suggestions),
                    summary = stringResource(AiRes.string.ai_settings_suggestions_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_message_circle) },
                    checked = replySuggestionEnabled,
                    onCheckedChange = onReplySuggestionEnabledChange,
                )
            }
            item {
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_settings_conversation_title),
                    summary = stringResource(AiRes.string.ai_settings_conversation_title_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_typography) },
                    onClick = { AiNavigator.toConversationTitleSettings() },
                )
            }
            item {
                // 端侧模型统一使用该开关；新建云端配置也以此为默认值。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_settings_thinking_default),
                    summary = stringResource(AiRes.string.ai_settings_thinking_default_summary),
                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_brain) },
                    checked = thinkingDefault,
                    onCheckedChange = onThinkingDefaultChange,
                )
            }
            item {
                // 自动压缩默认值同样只作用于新建配置，编辑已有配置不覆盖用户选择。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_settings_auto_compaction),
                    summary = stringResource(AiRes.string.ai_settings_auto_compaction_summary),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_arrows_minimize) },
                    checked = autoCompactionDefault,
                    onCheckedChange = onAutoCompactionDefaultChange,
                )
            }
            item {
                // 长期记忆属于对话上下文的一部分，与自动压缩同组。
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_settings_memory),
                    summary = stringResource(AiRes.string.ai_settings_memory_summary),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_database) },
                    onClick = { AiNavigator.toMemory() },
                )
            }
        }
    }
}

/**
 * 语音分组：识别与播报是两个独立功能，分别进入输入页与朗读页。
 *
 * @author Joker.X
 */
@Composable
internal fun AiSettingsVoiceCard() {
    AppCard {
        AppListGroup {
            item {
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_settings_speech_input),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_microphone) },
                    onClick = { AiNavigator.toSpeechInputSettings() },
                )
            }
            item {
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_settings_speech_output),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_volume) },
                    onClick = { AiNavigator.toSpeechOutputSettings() },
                )
            }
        }
    }
}

/**
 * 工具与权限分组：工具目录与决定模型可用能力的四类二级配置。
 *
 * 每项都在二级页面内完成开关与权限管理，本页只保留入口；五类入口属于同一类集合，共用一个卡片。
 *
 * @author Joker.X
 */
@Composable
internal fun AiSettingsToolsCard(
    compactMode: Boolean,
    compactModeForced: Boolean,
    onCompactModeChange: (Boolean) -> Unit,
) {
    AppCard {
        AppListGroup {
            item {
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_settings_tools_list),
                    summary = stringResource(AiRes.string.ai_settings_tools_list_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_tool) },
                    onClick = { AiNavigator.toTools() },
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_tools_compact_mode_title),
                    summary = stringResource(AiImplRes.string.ai_tools_compact_mode_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_tool) },
                    checked = compactMode,
                    enabled = !compactModeForced,
                    onCheckedChange = onCompactModeChange,
                )
            }
            item {
                // 技能列表与工具列表同级：两者都决定模型这一轮能用哪些能力。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.ai_settings_skills),
                    summary = stringResource(AiImplRes.string.ai_settings_skills_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_puzzle) },
                    onClick = { AiNavigator.toSkills() },
                )
            }
            item {
                // 外部 MCP 服务器的工具与内置工具进入同一份目录，入口与工具列表并列。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.ai_mcp_settings_entry),
                    summary = stringResource(AiImplRes.string.ai_mcp_settings_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_server) },
                    onClick = { AiNavigator.toMcpServers() },
                )
            }
            item {
                // 子智能体设置决定模型可委派的独立模型、思考强度与并发步数上限，入口与工具列表并列。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.ai_subagent_settings_entry),
                    summary = stringResource(AiImplRes.string.ai_subagent_settings_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_users) },
                    onClick = { AiNavigator.toSubagents() },
                )
            }
            item {
                // 网页工具的搜索后端与抓取上限决定联网工具能否工作，入口与工具列表并列。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.ai_web_tools_entry),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_world) },
                    onClick = { AiNavigator.toWebTools() },
                )
            }
            item {
                // 生图渠道、密钥来源与默认偏好决定 generate_image 是否发布以及使用哪个模型。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.imagegen_settings_entry),
                    summary = stringResource(AiImplRes.string.imagegen_settings_summary),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_photo) },
                    onClick = { AiNavigator.toImageGenSettings() },
                )
            }
        }
    }
}

/**
 * 显示与提示分组：悬浮球开关与灵动岛设置入口。
 *
 * @param floatingBallEnabled 是否启用悬浮球
 * @param onFloatingBallEnabledChange 悬浮球开关回调
 * @param onIslandSettingsClick 灵动岛设置入口回调，需要先补齐无障碍能力
 * @author Joker.X
 */
@Composable
internal fun AiSettingsDisplayCard(
    floatingBallEnabled: Boolean,
    onFloatingBallEnabledChange: (Boolean) -> Unit,
    onIslandSettingsClick: () -> Unit,
) {
    AppCard {
        AppListGroup {
            item(key = "ai-floating-ball") {
                // 悬浮球默认关闭；开启后需无障碍服务连接才会显示。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_settings_floating_ball),
                    summary = stringResource(AiRes.string.ai_settings_floating_ball_summary),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_microphone) },
                    checked = floatingBallEnabled,
                    onCheckedChange = onFloatingBallEnabledChange,
                )
            }
            item(key = "ai-island-settings") {
                AppArrowPreference(
                    title = stringResource(AiRes.string.ai_island_settings),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_bell) },
                    onClick = onIslandSettingsClick,
                )
            }
        }
    }
}

/**
 * 自动化配置分组：小窗执行方式、页面识别、完成校验与执行期截图。
 *
 * 这些开关只在操作其他应用时生效；小窗内操作随小窗开关展开，识别方式随模型图片能力显隐。
 *
 * @param settings AI 设置状态
 * @param visionSupported 当前模型是否支持图片识别
 * @param recordScreenshots 是否在每次工具执行后保存截图
 * @param pipEnabled 是否启用小窗
 * @param pipOperable 是否允许在小窗内操作
 * @param onPipEnabledChange 小窗开关回调
 * @param onPipOperableChange 小窗内操作开关回调
 * @param onRecognitionModeChange 识别模式回调
 * @param onTaskVerifyEnabledChange 完成校验回调
 * @param onRecordScreenshotsChange 操作截图回调
 * @author Joker.X
 */
@Composable
internal fun AiSettingsAutomationCard(
    settings: AiSettingsUiState,
    visionSupported: Boolean,
    recordScreenshots: Boolean,
    pipEnabled: Boolean,
    pipOperable: Boolean,
    onPipEnabledChange: (Boolean) -> Unit,
    onPipOperableChange: (Boolean) -> Unit,
    onRecognitionModeChange: (RecognitionMode) -> Unit,
    onTaskVerifyEnabledChange: (Boolean) -> Unit,
    onRecordScreenshotsChange: (Boolean) -> Unit,
) {
    // 识别方式统一在 AI 设置中维护；模型不具备图片能力时不提供该选项。
    val recognitionExpanded = visionSupported
    AppCard {
        AppListGroup {
            item(key = "ai-pip") {
                // 小窗依赖高级权限：虚拟屏建屏、跨屏启动与定向注入都需要 shell 身份。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_pip_setting_title),
                    summary = stringResource(AiRes.string.ai_pip_setting_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_picture_in_picture) },
                    checked = pipEnabled,
                    onCheckedChange = onPipEnabledChange,
                )
            }
            // 小窗未开启时该开关没有作用对象，行常驻并由展开分组收起，收起时不绘制行间分隔线。
            item(key = "ai-pip-operate", showDivider = pipEnabled) {
                AppExpandableGroupContent(expanded = pipEnabled) {
                    AppSwitchPreference(
                        title = stringResource(AiRes.string.ai_pip_operate_title),
                        summary = stringResource(AiRes.string.ai_pip_operate_summary),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_hand_click) },
                        checked = pipOperable,
                        onCheckedChange = onPipOperableChange,
                    )
                }
            }
            // 识别方式行常驻并通过展开分组显隐，收起时不绘制行间分隔线。
            item(key = "ai-recognition-mode", showDivider = recognitionExpanded) {
                AppExpandableGroupContent(expanded = recognitionExpanded) {
                    AppDropdownPreference(
                        title = stringResource(AiRes.string.ai_settings_recognition_title),
                        summary = stringResource(recognitionModeSummary(settings.recognitionMode)),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_eye) },
                        items = RecognitionMode.entries.map { stringResource(recognitionModeTitle(it)) },
                        // 菜单项按识别方式给出综合、节点与视觉图标。
                        itemIcons = RecognitionMode.entries.map {
                            when (it) {
                                RecognitionMode.AUTO -> AiImplRes.drawable.ic_tabler_arrows_split_2
                                RecognitionMode.NODE -> AiImplRes.drawable.ic_tabler_hierarchy
                                RecognitionMode.VISION -> AiImplRes.drawable.ic_tabler_eye
                            }
                        },
                        selectedIndex = RecognitionMode.entries
                            .indexOf(settings.recognitionMode)
                            .coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            RecognitionMode.entries.getOrNull(index)?.let(onRecognitionModeChange)
                        },
                    )
                }
            }
            item(key = "ai-task-verify") {
                // 完成校验为可选的额外推理，默认关闭：关闭时模型输出 done 即视为任务完成。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_task_verify),
                    summary = stringResource(AiRes.string.ai_task_verify_summary),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_shield_check) },
                    checked = settings.taskVerifyEnabled,
                    onCheckedChange = onTaskVerifyEnabledChange,
                )
            }
            item(key = "ai-record-screenshots") {
                // 截图属于执行期副产物：关闭后不再采集，也不会写盘。
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_settings_record_screenshots),
                    summary = stringResource(AiRes.string.ai_settings_record_screenshots_summary),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_photo) },
                    checked = recordScreenshots,
                    onCheckedChange = onRecordScreenshotsChange,
                )
            }
        }
    }
}