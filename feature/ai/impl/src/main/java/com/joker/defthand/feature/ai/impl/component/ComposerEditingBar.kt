package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.AiComposerStats
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase

/**
 * 输入胶囊的编辑与录音形态。
 *
 * 收起、展开与录音共用同一棵控件树，每种控件只有一个实例：
 * 文本框固定在输入行，录音形态把输入行内容换成识别文本与波形；
 * 加号 / 取消录音共用一个左侧槽位，麦克风 / 发送 / 停止对话 / 停止录音共用一个右侧动作槽。
 * 两个槽位贴在卡片内容底部，收起时落在输入行两侧，展开时由工具行高度带到工具行两侧；
 * 形态切换只改变工具行高度、输入行内边距与槽位内容，槽位实例不重建。
 *
 * 槽位状态映射：空闲无内容为「加号 + 麦克风」，有可发送内容为「加号 + 发送」，
 * 对话运行中为「加号 + 停止对话」，录音中为「取消 + 停止录音」。
 * 上下文环与模型选择只在展开形态组合：上下文环紧邻加号落在左侧且不铺按钮底色，
 * 模型选择落在右侧动作槽之前；录音形态工具行高度为 0，两者都不会出现。
 *
 * @param contract 输入胶囊契约
 * @param expanded 是否展开
 * @param recording 是否录音中
 * @param recognitionText 识别中的实时文本
 * @param recognitionLevel 识别中的归一化音量
 * @param attachments 待发送附件
 * @param voiceEnabled 语音输入是否可用
 * @param hasContent 是否已有可发送内容
 * @param modelMenuExpanded 模型菜单是否展开
 * @param runControls 运行控制入口
 * @param textEntry 文本框内容槽，位置固定
 * @param onModelMenuExpandedChange 模型菜单展开状态变化回调
 * @param onAddMenuAction 选中附件入口回调
 * @param onDebugClick 打开当前对话调试页回调
 * @param onStartRecord 开始录音回调
 * @param onCancelRecord 取消录音回调
 * @param onStopRecord 停止录音回调
 * @param onSend 发送回调
 * @param onRemoveAttachment 移除附件回调
 * @param onTogglePause 长按停止对话切换暂停 / 继续回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ComposerEditingBar(
    contract: AiComposerContract,
    expanded: Boolean,
    recording: Boolean,
    recognitionText: String,
    recognitionLevel: Float = 0f,
    attachments: List<AiComposerAttachment>,
    voiceEnabled: Boolean,
    hasContent: Boolean,
    modelMenuExpanded: Boolean,
    runControls: AiRunControls,
    textEntry: @Composable () -> Unit,
    onModelMenuExpandedChange: (Boolean) -> Unit,
    onAddMenuAction: (AiComposerAttachAction) -> Unit,
    onDebugClick: () -> Unit = {},
    onStartRecord: () -> Unit,
    onCancelRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onSend: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 收起态输入行两侧为槽位让位；展开态槽位落到工具行，输入行铺满整行。
    val inputRowInset by animateDpAsState(
        targetValue = if (expanded) 0.dp else ComposerActionButtonSize + SpaceHorizontalSmall,
        animationSpec = ComposerMorphDpSpec,
        label = "composerInputRowInset",
    )
    // 工具行高度：收起与录音形态为 0，展开形态为顶部间距加按钮高度；槽位贴底排列，随该高度同步下移。
    val toolRowHeight by animateDpAsState(
        targetValue = if (expanded) ComposerActionButtonSize + SpaceVerticalSmall else 0.dp,
        animationSpec = ComposerMorphDpSpec,
        label = "composerToolRowHeight",
    )
    // 工具行内容透明度：与高度同源，收起到底时完全透明，不与裁剪相交。
    val toolRowAlpha = (toolRowHeight / (ComposerActionButtonSize + SpaceVerticalSmall)).coerceIn(0f, 1f)
    // 两端槽位由同一个状态表决定：录音、对话运行中、有可发送内容与空闲各自只有一个确定语义。
    val slotState = composerSlotState(
        recording = recording,
        runControls = runControls,
        hasContent = hasContent,
    )
    Box(modifier = modifier.fillMaxWidth()) {
        AppColumn {
            // 录音形态只保留输入行，附件条不参与组合。
            if (!recording && attachments.isNotEmpty()) {
                AiComposerAttachmentStrip(
                    attachments = attachments,
                    onRemove = onRemoveAttachment,
                )
                Spacer(modifier = Modifier.height(SpaceVerticalSmall))
            }
            // 输入行：编辑形态为唯一文本框，录音形态为识别文本与波形，两者互斥。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ComposerActionButtonSize)
                    .padding(horizontal = inputRowInset),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (recording) {
                    ComposerRecordingBar(partialText = recognitionText, level = recognitionLevel)
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                    ) {
                        textEntry()
                    }
                }
            }
            // 工具行：展开形态独有，高度与横向内容共用同一动画规格。
            // 内容随高度同步淡出，避免收起过程中越过输入行；不使用裁剪，裁剪会切掉按钮的涟漪。
            // 淡出使用逐帧混合（ModulateAlpha），省掉默认透明度策略生成的离屏层。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(toolRowHeight)
                    .graphicsLayer {
                        alpha = toolRowAlpha
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                ComposerToolRow(
                    contract = contract,
                    expanded = expanded,
                    modelMenuExpanded = modelMenuExpanded,
                    onModelMenuExpandedChange = onModelMenuExpandedChange,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
        // 唯一左侧槽位：加号或取消录音，贴底对齐，随工具行高度在输入行与工具行之间位移。
        ComposerLeadingSlot(
            action = slotState.leading,
            onAddMenuAction = onAddMenuAction,
            onCancelRecord = onCancelRecord,
            onDebugClick = onDebugClick,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        // 上下文入口：展开态紧邻加号落在左侧，与加号共用底对齐基线；收起与录音形态不组合。
        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = ComposerActionButtonSize + SpaceHorizontalSmall),
            enter = fadeIn(ComposerMorphFloatSpec),
            exit = fadeOut(ComposerMorphFloatSpec),
        ) {
            ComposerContextSlot(contract = contract)
        }
        // 唯一动作槽：麦克风、发送、停止对话或停止录音，贴底对齐。
        ComposerActionSlot(
            action = slotState.trailing,
            voiceEnabled = voiceEnabled,
            runControls = runControls,
            onStartRecord = onStartRecord,
            onSend = onSend,
            onStopRecord = onStopRecord,
            onTogglePause = onTogglePause,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

/**
 * 展开形态的工具行：模型选择。
 *
 * 工具行只在展开形态组合内容，收起与录音形态不产生模型入口的实例；
 * 左侧为加号与上下文入口让位，模型入口随展开宽度从行尾生长。
 *
 * @param contract 输入胶囊契约
 * @param expanded 是否展开
 * @param modelMenuExpanded 模型菜单是否展开
 * @param onModelMenuExpandedChange 模型菜单展开状态变化回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun ComposerToolRow(
    contract: AiComposerContract,
    expanded: Boolean,
    modelMenuExpanded: Boolean,
    onModelMenuExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 工具行左侧依次放置加号与上下文入口：起始内边距同时让开两个 40dp 槽位及其间距，
    // 避免窄屏下模型胶囊从上下文圆环下方起排而产生遮挡。
    val toolRowLeadingInset = ComposerActionButtonSize * 2 + SpaceHorizontalSmall * 2
    AppRow(
        // 高度由所需值固定，超出工具行的部分交给外层裁剪，按钮在展开过程中不被压扁。
        modifier = modifier
            .fillMaxWidth()
            .requiredHeight(ComposerActionButtonSize)
            .padding(
                start = toolRowLeadingInset,
                end = ComposerActionButtonSize + SpaceHorizontalSmall,
            ),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 弹性占位把模型入口推到行尾，加号、上下文入口与右侧动作槽占据的位置由两侧内边距让开。
        Spacer(modifier = Modifier.weight(1f))
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(ComposerMorphFloatSpec) +
                expandHorizontally(
                    animationSpec = ComposerMorphSizeSpec,
                    expandFrom = Alignment.End,
                ),
            exit = fadeOut(ComposerMorphFloatSpec) +
                shrinkHorizontally(
                    animationSpec = ComposerMorphSizeSpec,
                    shrinkTowards = Alignment.End,
                ),
        ) {
            AiComposerModelMenu(
                contract = contract,
                expanded = modelMenuExpanded,
                onExpandedChange = onModelMenuExpandedChange,
            )
        }
    }
}

/**
 * 左侧上下文用量入口。
 *
 * 统计输入包含运行用量、上下文窗口、压缩状态与会话累计统计，只在本入口订阅；
 * 收起与录音形态不组合本入口，因此也不会启动统计流收集。
 *
 * @param contract 输入胶囊契约
 * @author Joker.X
 */
@Composable
private fun ComposerContextSlot(contract: AiComposerContract) {
    val runUsage by contract.runUsage.collectAsStateWithLifecycle()
    val contextWindow by contract.contextWindow.collectAsStateWithLifecycle()
    val compaction by contract.compaction.collectAsStateWithLifecycle()
    val sessionStats by contract.sessionStats.collectAsStateWithLifecycle()
    val canCompact by contract.canCompactContext.collectAsStateWithLifecycle()
    val stats = remember(runUsage, contextWindow, compaction, sessionStats) {
        AiComposerStats(
            usage = runUsage,
            contextWindow = contextWindow,
            compaction = compaction,
            session = sessionStats,
        )
    }
    AiContextUsageButton(
        stats = stats,
        canCompact = canCompact,
        onCompact = contract::compactCurrentContext,
    )
}

/**
 * 输入形态预览样例：统一主题、卡片外壳与输入行内容。
 *
 * @param expanded 是否展开
 * @param recording 是否录音中
 * @param task 任务输入
 * @param hasContent 是否展示发送按钮
 * @param recognitionText 识别中的实时文本
 * @param runControls 运行控制入口
 * @author Joker.X
 */
@Composable
private fun ComposerEditingBarSample(
    expanded: Boolean,
    recording: Boolean = false,
    task: String,
    hasContent: Boolean,
    recognitionText: String = "",
    recognitionLevel: Float = 0f,
    runControls: AiRunControls,
) {
    ComposerCardSurface(
        expanded = expanded,
        contentPadding = PaddingValues(if (expanded) 10.dp else 7.dp),
    ) {
        ComposerEditingBar(
            contract = AiChatPreviewComposerContract(taskDraft = task),
            expanded = expanded,
            recording = recording,
            recognitionText = recognitionText,
            recognitionLevel = recognitionLevel,
            attachments = emptyList(),
            voiceEnabled = true,
            hasContent = hasContent,
            modelMenuExpanded = false,
            runControls = runControls,
            textEntry = {
                ComposerTextEntry(
                    task = task,
                    onTaskChange = {},
                    interactionSource = remember { MutableInteractionSource() },
                    expanded = expanded,
                )
            },
            onModelMenuExpandedChange = {},
            onAddMenuAction = {},
            onStartRecord = {},
            onCancelRecord = {},
            onStopRecord = {},
            onSend = {},
            onRemoveAttachment = {},
            onTogglePause = {},
        )
    }
}

/**
 * 输入形态浅色与深色预览：收起、展开、有内容、对话运行中与录音中纵向排列。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerEditingBarPreview() {
    val task = "每天早上9点帮我推送AI行业动态"
    AppTheme {
        AppColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpaceHorizontalLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge),
        ) {
            // 收起且无内容：加号 + 占位文本 + 麦克风。
            ComposerEditingBarSample(
                expanded = false,
                task = "",
                hasContent = false,
                runControls = AiRunControls(),
            )
            // 收起且有内容：动作槽由麦克风换成主题色发送。
            ComposerEditingBarSample(
                expanded = false,
                task = task,
                hasContent = true,
                runControls = AiRunControls(),
            )
            // 展开且无内容：左侧出现上下文圆环，行尾出现模型选择，动作槽为麦克风。
            ComposerEditingBarSample(
                expanded = true,
                task = "",
                hasContent = false,
                runControls = AiRunControls(),
            )
            // 展开且有内容：动作槽为主题色发送。
            ComposerEditingBarSample(
                expanded = true,
                task = task,
                hasContent = true,
                runControls = AiRunControls(),
            )
            // 对话运行中：动作槽为主题色停止对话，长按在暂停与继续之间切换。
            ComposerEditingBarSample(
                expanded = true,
                task = "",
                hasContent = false,
                runControls = AiRunControls(phase = AgentRunPhase.RUNNING),
            )
            // 录音中：取消 + 识别文本 / 波形 + 非主题色停止录音，无发送、无上下文与模型选择。
            ComposerEditingBarSample(
                expanded = false,
                recording = true,
                task = "",
                hasContent = false,
                recognitionText = "帮我打开抖音搜索原神",
                recognitionLevel = 0.55f,
                runControls = AiRunControls(),
            )
        }
    }
}
