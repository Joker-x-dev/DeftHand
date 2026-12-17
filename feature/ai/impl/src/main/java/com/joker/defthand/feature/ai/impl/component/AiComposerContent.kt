package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.feature.ai.impl.preview.previewComposerInputActions
import com.joker.defthand.feature.ai.impl.preview.previewComposerInputState
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase

/**
 * 输入胶囊的即时交互状态。
 *
 * @param task 任务输入
 * @param active 是否展开：聚焦、已有文本或模型菜单展开；待发送附件不参与展开判定
 * @param recording 是否处于录音形态
 * @param voiceEnabled 语音输入是否可用
 * @param recognitionText 识别中的实时文本
 * @param recognitionLevel 识别中的归一化输入音量
 * @param attachments 待发送附件
 * @param modelMenuExpanded 模型选择菜单是否展开
 * @author Joker.X
 */
internal data class AiComposerInputState(
    val task: String,
    val active: Boolean,
    val recording: Boolean,
    val voiceEnabled: Boolean,
    val recognitionText: String,
    val attachments: List<AiComposerAttachment>,
    val modelMenuExpanded: Boolean,
    val recognitionLevel: Float = 0f,
)

/**
 * 输入胶囊的即时交互回调。
 *
 * @param onTaskChange 任务输入变化回调
 * @param onSend 提交任务回调
 * @param onRemoveAttachment 移除附件回调
 * @param onStartRecord 开始录音回调
 * @param onCancelRecord 取消录音回调
 * @param onStopRecord 停止录音回调
 * @param onAddMenuAction 选中附件入口回调
 * @param onDebugClick 打开当前对话调试页回调
 * @param onModelMenuExpandedChange 模型菜单展开状态变更回调
 * @author Joker.X
 */
internal data class AiComposerInputActions(
    val onTaskChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onRemoveAttachment: (String) -> Unit,
    val onStartRecord: () -> Unit,
    val onCancelRecord: () -> Unit,
    val onStopRecord: () -> Unit,
    val onAddMenuAction: (AiComposerAttachAction) -> Unit,
    val onDebugClick: () -> Unit = {},
    val onModelMenuExpandedChange: (Boolean) -> Unit,
)

/**
 * 无状态输入胶囊内容。
 *
 * 外壳为 [ComposerCardSurface]，编辑与录音形态都由单实例控件树 [ComposerEditingBar] 承载：
 * 收起与展开共用同一棵控件树，文本框不迁移，切换形态时文本、光标与键盘焦点保持；
 * 录音形态把输入行内容换成 [ComposerRecordingBar] 的识别文本与波形，两端槽位换成取消 / 停止录音。
 *
 * @param contract 输入胶囊契约
 * @param inputState 输入胶囊交互状态
 * @param inputActions 输入胶囊交互回调
 * @param interactionSource 输入交互源，用于跟踪聚焦
 * @param runControls 运行控制入口
 * @param onTogglePause 长按停止按钮切换暂停/继续回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiComposerContent(
    contract: AiComposerContract,
    inputState: AiComposerInputState,
    inputActions: AiComposerInputActions,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    runControls: AiRunControls = AiRunControls(),
    onTogglePause: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val expanded = inputState.active && !inputState.recording
    val hasContent = inputState.task.isNotBlank() || inputState.attachments.isNotEmpty()
    // 卡片内边距随形态过渡，与高度、圆角、留白共用同一动画规格。
    val contentPadding by animateDpAsState(
        targetValue = if (expanded) 10.dp else 7.dp,
        animationSpec = ComposerMorphDpSpec,
        label = "composerContentPadding",
    )
    // 文本框只有一个调用位置：收起与展开共用同一条输入行，不需要跨形态迁移组合实例。
    val textEntry: @Composable (Boolean) -> Unit = { entryExpanded ->
        ComposerTextEntry(
            task = inputState.task,
            onTaskChange = inputActions.onTaskChange,
            interactionSource = interactionSource,
            expanded = entryExpanded,
        )
    }
    ComposerCardSurface(
        expanded = expanded,
        modifier = modifier,
        contentPadding = PaddingValues(contentPadding),
    ) {
        // 收起、展开与录音共用同一棵控件树：文本框只在编辑形态组合，两端槽位由状态表决定内容。
        ComposerEditingBar(
            contract = contract,
            expanded = expanded,
            recording = inputState.recording,
            recognitionText = inputState.recognitionText,
            recognitionLevel = inputState.recognitionLevel,
            attachments = inputState.attachments,
            voiceEnabled = inputState.voiceEnabled,
            hasContent = hasContent,
            modelMenuExpanded = inputState.modelMenuExpanded,
            runControls = runControls,
            textEntry = { textEntry(expanded) },
            onModelMenuExpandedChange = inputActions.onModelMenuExpandedChange,
            onAddMenuAction = inputActions.onAddMenuAction,
            onDebugClick = inputActions.onDebugClick,
            onStartRecord = inputActions.onStartRecord,
            onCancelRecord = inputActions.onCancelRecord,
            onStopRecord = inputActions.onStopRecord,
            onSend = inputActions.onSend,
            onRemoveAttachment = inputActions.onRemoveAttachment,
            onTogglePause = onTogglePause,
        )
    }
}

/**
 * 输入胶囊预览容器：统一主题、背景与四周留白。
 *
 * @param content 预览内容
 * @author Joker.X
 */
@Composable
private fun AiComposerPreviewScaffold(content: @Composable () -> Unit) {
    AppTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceHorizontalLarge),
        ) {
            content()
        }
    }
}

/**
 * 输入胶囊预览：未聚焦（单行胶囊）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerIdlePreview() {
    AiComposerPreviewScaffold {
        AiComposerContent(
            contract = AiChatPreviewComposerContract(),
            inputState = previewComposerInputState(),
            inputActions = previewComposerInputActions(),
        )
    }
}

/**
 * 输入胶囊预览：聚焦（展开，空文本）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerFocusedPreview() {
    AiComposerPreviewScaffold {
        AiComposerContent(
            contract = AiChatPreviewComposerContract(),
            inputState = previewComposerInputState(active = true),
            inputActions = previewComposerInputActions(),
        )
    }
}

/**
 * 输入胶囊预览：聚焦且输入文字。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerTypedPreview() {
    val task = "每天早上9点帮我推送AI行业动态"
    AiComposerPreviewScaffold {
        AiComposerContent(
            contract = AiChatPreviewComposerContract(taskDraft = task),
            inputState = previewComposerInputState(task = task, active = true),
            inputActions = previewComposerInputActions(),
        )
    }
}

/**
 * 输入胶囊预览：生成中形态。
 *
 * 输入框保持可编辑，右下角由发送换成圆形停止按钮。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerRunningPreview() {
    AiComposerPreviewScaffold {
        AiComposerContent(
            contract = AiChatPreviewComposerContract(),
            inputState = previewComposerInputState(active = true),
            inputActions = previewComposerInputActions(),
            runControls = AiRunControls(phase = AgentRunPhase.RUNNING),
        )
    }
}

/**
 * 输入胶囊预览：录音形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiComposerRecordingPreview() {
    AiComposerPreviewScaffold {
        AiComposerContent(
            contract = AiChatPreviewComposerContract(),
            inputState = previewComposerInputState(
                recording = true,
                recognitionText = "帮我打开抖音搜索原神",
            ),
            inputActions = previewComposerInputActions(),
        )
    }
}
