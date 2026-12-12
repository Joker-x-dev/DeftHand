package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSheetMargins
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringMessage
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringRole
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringSuggestion
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.TextField
import androidx.compose.ui.Alignment
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * AI 写规则的对话弹层。
 *
 * 单个输入框装不下"边聊边改"的用法，这里按对话组织：上面是消息流（AI 回复里直接带候选卡片），
 * 下面是输入行与快捷操作。候选卡片只在通过本地引擎验证（命中用户指定节点）后才会出现。
 *
 * @author Joker.X
 */
object RuleAiChatSheet {

    /**
     * 打开对话弹层。
     *
     * @param state 对话状态流（弹层内收集，保证流式追加时实时刷新）
     * @param onInputChange 输入内容变更
     * @param onSend 发送一句需求；传空串表示"让 AI 自己挑目标"
     * @param onCapture 采集当前页面快照
     * @param onApply 应用某个候选选择器
     * @param onDismiss 关闭弹层
     * @author Joker.X
     */
    fun show(
        state: StateFlow<RuleEditorAuthoringUiState>,
        onInputChange: (String) -> Unit,
        onSend: (String) -> Unit,
        onCapture: () -> Unit,
        onApply: (String) -> Unit,
        onDismiss: () -> Unit,
    ) {
        AppBottomSheetState.showContent(
            content = {
                RuleAiChatContent(
                    state = state.collectAsState().value,
                    onInputChange = onInputChange,
                    onSend = onSend,
                    onCapture = onCapture,
                    onApply = onApply,
                )
            },
            title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_title),
            onDismissRequest = {
                AppBottomSheetState.hide()
                onDismiss()
            },
            options = AppSheetOptions(
                outsideMargin = RuleEditorSheetMargins,
                insideMargin = RuleEditorSheetMargins,
            ),
        )
    }
}

/**
 * 对话弹层内容。
 *
 * @param state 对话状态
 * @param onInputChange 输入内容变更
 * @param onSend 发送回调
 * @param onCapture 采集快照回调
 * @param onApply 应用候选回调
 * @author Joker.X
 */
@Composable
fun RuleAiChatContent(
    state: RuleEditorAuthoringUiState,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onCapture: () -> Unit,
    onApply: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    // 新消息到达后滚到底：对话式交互里"看不到最新回复"是最伤体验的问题
    LaunchedEffect(state.messages.size, state.running) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }
    // 弹层底部按系统导航条预留，输入行不被手势条遮挡。
    AppColumn(modifier = Modifier.padding(bottom = sheetBottomSpace())) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            contentPadding = PaddingValues(vertical = SpaceVerticalSmall),
        ) {
            if (state.messages.isEmpty()) {
                item(key = "welcome") {
                    MessageBubble(
                        message = RuleEditorAuthoringMessage(
                            id = -1L,
                            role = RuleEditorAuthoringRole.Assistant,
                            text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_welcome),
                        ),
                        typewriter = false,
                        onApply = onApply,
                    )
                }
            }
            items(state.messages, key = { message -> message.id }) { message ->
                MessageBubble(
                    message = message,
                    // 只对最后一条 AI 消息做逐字显示，重发历史时不必重复动效
                    typewriter = !state.running && message.id == state.messages.lastOrNull()?.id,
                    onApply = onApply,
                )
            }
            if (state.running) {
                item(key = "thinking") {
                    AppText(
                        text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_thinking),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        }
        // 快捷操作：不填任何东西也能走通（留空＝让 AI 自己挑目标）
        AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            AppButton(text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_auto_target),
                onClick = { onSend("") }
            )
            AppButton(text = AppBottomSheetState.resolveString(RuleRes.string.rule_snapshot_capture_short),
                onClick = onCapture
            )
        }
        // 输入行：复用编辑页统一的弹层输入框（自带清空入口）
        AppRow(
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppInputView(
                value = state.input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_input_hint),
                showClearButton = true,
            )
            AppButton(text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_send),
                onClick = { if (!state.running) onSend(state.input) }
            )
        }
    }
}

/**
 * 一条消息气泡。
 *
 * @param message 消息
 * @param typewriter 是否逐字显示
 * @param onApply 应用候选回调
 * @author Joker.X
 */
@Composable
private fun MessageBubble(
    message: RuleEditorAuthoringMessage,
    typewriter: Boolean,
    onApply: (String) -> Unit,
) {
    val isUser = message.role == RuleEditorAuthoringRole.User
    // 逐字显示：只影响展示，不影响列表里的真实文本
    var revealed by remember(message.id) {
        mutableIntStateOf(if (typewriter) 0 else message.text.length)
    }
    // 候选卡片等文字打完再出现：先听到"找到了"，再看到具体选择器，顺序符合阅读预期
    var cardsVisible by remember(message.id) { mutableStateOf(message.candidates.isEmpty()) }
    LaunchedEffect(message.id) {
        while (revealed < message.text.length) {
            delay(TYPEWRITER_STEP_MILLIS)
            revealed += TYPEWRITER_CHARS_PER_STEP
        }
        revealed = message.text.length
        cardsVisible = true
    }
    AppColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isUser) 40.dp else 0.dp, end = if (isUser) 0.dp else 40.dp),
    ) {
        // Card 必须显式给满宽：否则文字会溢出卡片，渲染成"药丸 + 外面飘着正文"
        // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(
                color = if (isUser) AppColors.primaryContainer else AppColors.secondaryContainer,
            ),
        ) {
            AppColumn(padding = SpacePaddingMedium) {
                AppText(
                    text = message.text.take(revealed.coerceIn(0, message.text.length)),
                    level = AppTextLevel.SECONDARY,
                    color = if (isUser) AppColors.onPrimaryContainer else AppColors.onSurfaceContainer,
                )
                if (cardsVisible) {
                    message.candidates.forEach { candidate ->
                        CandidateCard(candidate = candidate, onApply = onApply)
                    }
                }
            }
        }
    }
}

/**
 * 候选选择器卡片。
 *
 * @param candidate 候选
 * @param onApply 应用回调
 * @author Joker.X
 */
@Composable
private fun CandidateCard(candidate: RuleEditorAuthoringSuggestion, onApply: (String) -> Unit) {
    AppColumn(padding = SpaceVerticalSmall) {
        AppText(
            text = candidate.selector,
            style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
            color = AppColors.onSurfaceContainer,
        )
        AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            AppText(
                text = AppBottomSheetState.resolveString(
                    RuleRes.string.rule_editor_ai_match_count,
                    candidate.matchCount,
                ),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceContainerVariant,
            )
            AppButton(text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_ai_apply),
                onClick = { onApply(candidate.selector) }
            )
        }
    }
}

/** 逐字显示每一步的间隔（毫秒）。 */
private const val TYPEWRITER_STEP_MILLIS = 24L

/** 逐字显示每一步追加的字符数。 */
private const val TYPEWRITER_CHARS_PER_STEP = 2

/**
 * 对话弹层浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleAiChatContentPreview() {
    com.joker.defthand.core.designsystem.theme.AppTheme {
        RuleAiChatContent(
            state = RuleEditorAuthoringUiState(
                messages = listOf(
                    RuleEditorAuthoringMessage(
                        id = 1,
                        role = RuleEditorAuthoringRole.User,
                        text = "开屏广告的跳过按钮",
                    ),
                    RuleEditorAuthoringMessage(
                        id = 2,
                        role = RuleEditorAuthoringRole.Assistant,
                        text = "找到 1 个可用选择器",
                        candidates = listOf(
                            RuleEditorAuthoringSuggestion(selector = "[vid=\"skip\"]", matchCount = 1),
                        ),
                    ),
                ),
            ),
            onInputChange = {},
            onSend = {},
            onCapture = {},
            onApply = {},
        )
    }
}
