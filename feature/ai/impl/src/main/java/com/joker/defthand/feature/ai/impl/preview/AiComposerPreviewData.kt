package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.component.AiComposerInputActions
import com.joker.defthand.feature.ai.impl.component.AiComposerInputState
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment

/** 输入胶囊预览用的空动作集合。 */
internal fun previewComposerInputActions(): AiComposerInputActions = AiComposerInputActions(
    onTaskChange = {},
    onSend = {},
    onRemoveAttachment = {},
    onStartRecord = {},
    onCancelRecord = {},
    onStopRecord = {},
    onAddMenuAction = {},
    onModelMenuExpandedChange = {},
)

/**
 * 构造输入胶囊预览状态。
 *
 * @param task 任务输入
 * @param active 是否展开
 * @param recording 是否处于录音形态
 * @param voiceEnabled 语音输入是否可用
 * @param recognitionText 识别中的实时文本
 * @param attachments 待发送附件
 * @param modelMenuExpanded 模型菜单是否展开
 * @return 预览状态
 */
internal fun previewComposerInputState(
    task: String = "",
    active: Boolean = false,
    recording: Boolean = false,
    voiceEnabled: Boolean = true,
    recognitionText: String = "",
    attachments: List<AiComposerAttachment> = emptyList(),
    modelMenuExpanded: Boolean = false,
): AiComposerInputState = AiComposerInputState(
    task = task,
    active = active,
    recording = recording,
    voiceEnabled = voiceEnabled,
    recognitionText = recognitionText,
    attachments = attachments,
    modelMenuExpanded = modelMenuExpanded,
)
