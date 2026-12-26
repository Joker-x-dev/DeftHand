package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.lazy.itemsIndexed
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall as GroupBottomSpacing
import androidx.compose.foundation.layout.padding
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.component.AgentDebugField
import com.joker.defthand.feature.ai.impl.component.AgentDebugHint
import com.joker.defthand.feature.ai.impl.component.AgentDebugLabeledBlock
import com.joker.defthand.feature.ai.impl.component.AgentDebugRoundCard
import com.joker.defthand.feature.ai.impl.component.AgentDebugSection
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugFormatter
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugDetails
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugRound
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace
import com.joker.defthand.feature.ai.impl.viewmodel.AgentDebugViewModel

/**
 * 当前对话调试页路由入口。
 *
 * 收集当前会话信息、全部消息行与运行期原始记录，并把复制、导出和清空操作交给页面层。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AgentDebugRoute(
    viewModel: AgentDebugViewModel = hiltViewModel(),
) {
    // 当前会话标识，页面标题与导出内容都以它为准。
    val conversationId by viewModel.conversationId.collectAsStateWithLifecycle()
    // 当前会话信息，用于展示标题与时间。
    val conversation by viewModel.conversation.collectAsStateWithLifecycle()
    // 当前会话的全部消息行。
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    // 当前会话的运行期原始记录。
    val traces by viewModel.traces.collectAsStateWithLifecycle()
    // 按轮次归并后的调试视图。
    val rounds by viewModel.rounds.collectAsStateWithLifecycle()
    // 消息字段格式化结果。
    val messageFields by viewModel.messageFields.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 导出文本在打开文件选择器前冻结，回调里只负责写入。
    val pendingExport = remember { mutableListOf<String>() }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = pendingExport.firstOrNull().orEmpty()
        pendingExport.clear()
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("openOutputStream returned null")
        }.isSuccess
        AppSnackbar.show(
            message = AppSnackbar.resolveString(
                if (written) AiImplRes.string.ai_debug_export_done else AiImplRes.string.ai_debug_export_failed,
            ),
        )
    }

    AgentDebugScreen(
        conversation = conversation,
        conversationId = conversationId,
        messages = messages,
        traces = traces,
        rounds = rounds,
        messageFields = messageFields,
        onBack = { navigateBack() },
        onClearTraces = viewModel::onClearTraces,
        onCopyAll = {
            val text = AgentDebugFormatter.exportConversation(conversation, conversationId, messages, traces)
            if (text.isBlank()) {
                AppSnackbar.show(
                    message = AppSnackbar.resolveString(AiImplRes.string.ai_debug_copy_empty),
                )
            } else {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("agent-debug", text))
                AppSnackbar.show(
                    message = AppSnackbar.resolveString(AiImplRes.string.ai_debug_copy_done),
                )
            }
        },
        onExport = {
            val text = AgentDebugFormatter.exportConversation(conversation, conversationId, messages, traces)
            if (text.isBlank()) {
                AppSnackbar.show(
                    message = AppSnackbar.resolveString(AiImplRes.string.ai_debug_copy_empty),
                )
            } else {
                pendingExport.clear()
                pendingExport.add(text)
                exportLauncher.launch("agent-debug-" + System.currentTimeMillis() + ".txt")
            }
        },
    )
}

/**
 * 当前对话调试页骨架。
 *
 * 顶部栏右上角菜单承载复制、导出与清空动作，页面正文按会话信息、分轮运行数据与消息记录分段。
 *
 * @param conversation 当前会话信息
 * @param conversationId 当前会话标识
 * @param messages 当前会话的全部消息行
 * @param traces 当前会话的运行期原始记录
 * @param rounds 按轮次归并后的调试视图
 * @param messageFields 消息字段格式化结果
 * @param onBack 返回回调
 * @param onClearTraces 清空运行记录回调
 * @param onCopyAll 复制全部内容回调
 * @param onExport 导出为文件回调
 * @author Joker.X
 */
@Composable
internal fun AgentDebugScreen(
    conversation: AiConversation? = null,
    conversationId: String? = null,
    messages: List<AiMessageEntity> = emptyList(),
    traces: List<AgentDebugTrace.Record> = emptyList(),
    rounds: List<AgentDebugRound> = emptyList(),
    messageFields: Map<String, List<Pair<String, String>>> = emptyMap(),
    onBack: () -> Unit = {},
    onClearTraces: () -> Unit = {},
    onCopyAll: () -> Unit = {},
    onExport: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_debug_title),
        onBackClick = onBack,
        topBarActions = {
            AgentDebugActionsMenu(
                onCopyAll = onCopyAll,
                onExport = onExport,
                onClearTraces = onClearTraces,
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        AgentDebugContent(
            contentPadding = paddingValues,
            conversation = conversation,
            conversationId = conversationId,
            messages = messages,
            traces = traces,
            rounds = rounds,
            messageFields = messageFields,
        )
    }
}

/**
 * 顶部栏更多操作菜单。
 *
 * @param onCopyAll 复制全部内容回调
 * @param onExport 导出为文件回调
 * @param onClearTraces 清空运行记录回调
 * @author Joker.X
 */
@Composable
private fun AgentDebugActionsMenu(
    onCopyAll: () -> Unit,
    onExport: () -> Unit,
    onClearTraces: () -> Unit,
) {
    val entry = AppDropdownGroup(
        items = listOf(
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_debug_copy_all),
                icon = { iconModifier -> AppMenuIcon(CoreRes.drawable.ic_tabler_copy, iconModifier) },
                onClick = onCopyAll,
            ),
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_debug_export),
                icon = { iconModifier -> AppMenuIcon(CoreRes.drawable.ic_tabler_download, iconModifier) },
                onClick = onExport,
            ),
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_debug_clear_traces),
                icon = { iconModifier -> AppMenuIcon(CoreRes.drawable.ic_tabler_trash, iconModifier) },
                alert = true,
                onClick = onClearTraces,
            ),
        ),
    )
    AppIconDropdownMenu(group = entry) {
        CommonIcon(
            painter = painterResource(AiImplRes.drawable.ic_tabler_dots),
            contentDescription = stringResource(AiImplRes.string.ai_debug_menu_actions),
        )
    }
}

/**
 * 当前对话调试页内容。
 *
 * 会话信息之后按轮次展示每次模型请求的参数、系统提示词、上下文消息、工具声明与模型响应，
 * 再展示落库消息记录；各区块均可展开，避免大段原始内容直接铺满页面。
 *
 * @param contentPadding 页面安全区边距
 * @param conversation 当前会话信息
 * @param conversationId 当前会话标识
 * @param messages 当前会话的全部消息行
 * @param traces 当前会话的运行期原始记录
 * @param rounds 按轮次归并后的调试视图
 * @param messageFields 消息字段格式化结果
 * @author Joker.X
 */
@Composable
private fun AgentDebugContent(
    contentPadding: PaddingValues,
    conversation: AiConversation?,
    conversationId: String?,
    messages: List<AiMessageEntity>,
    traces: List<AgentDebugTrace.Record>,
    rounds: List<AgentDebugRound>,
    messageFields: Map<String, List<Pair<String, String>>>,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        animatedPageItem(key = "debug-conversation") {
            AppColumn(modifier = Modifier.padding(bottom = GroupBottomSpacing)) {
                AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_debug_section_conversation))
                AgentDebugConversationCard(conversation = conversation, conversationId = conversationId)
            }
        }
        if (messages.isEmpty() && traces.isEmpty()) {
            animatedPageItem(key = "debug-empty") {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(SpacePaddingLarge),
                ) {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_debug_empty),
                        level = AppTextLevel.BODY,
                    )
                }
            }
        } else {
            if (rounds.isEmpty()) {
                animatedPageItem(key = "debug-trace-empty") {
                    AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_debug_section_rounds, rounds.size))
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(SpacePaddingLarge),
                    ) {
                        AppText(
                            text = stringResource(AiImplRes.string.ai_debug_trace_empty),
                            level = AppTextLevel.CAPTION,
                        )
                    }
                }
            } else {
                itemsIndexed(rounds, key = { _, round -> round.key }) { index, round ->
                    AppColumn(modifier = Modifier.animateItem()) {
                        if (index == 0) {
                            AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_debug_section_rounds, rounds.size))
                        }
                        AgentDebugRoundCard(round)
                    }
                }
            }
            if (messages.isEmpty()) {
                animatedPageItem(key = "debug-message-empty") {
                    AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_debug_section_messages, messages.size))
                    AgentDebugHint(stringResource(AiImplRes.string.ai_debug_message_list_empty))
                }
            } else {
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    AppColumn(modifier = Modifier.animateItem()) {
                        if (index == 0) {
                            AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_debug_section_messages, messages.size))
                        }
                        AgentDebugMessageCard(
                            message = message,
                            fields = messageFields[message.id].orEmpty(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 会话信息卡片。
 *
 * @param conversation 当前会话信息
 * @param conversationId 当前会话标识
 * @author Joker.X
 */
@Composable
private fun AgentDebugConversationCard(
    conversation: AiConversation?,
    conversationId: String?,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(SpacePaddingLarge),
    ) {
        AppText(
            text = conversation?.title?.takeIf { it.isNotBlank() }
                ?: stringResource(AiImplRes.string.ai_debug_no_conversation),
            level = AppTextLevel.SUBTITLE,
        )
        SpaceVerticalXSmall()
        AppText(
            text = conversationId ?: stringResource(AiImplRes.string.ai_debug_no_conversation),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
        )
        if (conversation != null) {
            SpaceVerticalSmall()
            AppText(
                text = stringResource(AiImplRes.string.ai_debug_conversation_created) + " " +
                    AgentDebugFormatter.formatDateTime(conversation.createdAt) + "  ·  " +
                    stringResource(AiImplRes.string.ai_debug_conversation_updated) + " " +
                    AgentDebugFormatter.formatDateTime(conversation.updatedAt),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 单条消息卡。
 *
 * 头部用标签展示消息类型与状态，正文优先展示内容、思考或工具摘要；完整字段折叠在可展开分组中。
 *
 * @param message 消息行
 * @param fields 消息字段格式化结果
 * @author Joker.X
 */
@Composable
private fun AgentDebugMessageCard(
    message: AiMessageEntity,
    fields: List<Pair<String, String>>,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(SpacePaddingLarge),
    ) {
        AppRow(
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = "#" + message.sortIndex,
                level = AppTextLevel.SUBTITLE,
            )
            AppTag(text = messageTypeLabel(message.type), tone = messageTypeTone(message.type))
            AppTag(text = messageStatusLabel(message.status), tone = messageStatusTone(message.status))
        }
        SpaceVerticalXSmall()
        AppText(
            text = AgentDebugFormatter.formatDateTime(message.createdAt),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
        )
        SpaceVerticalSmall()
        AgentDebugMessageSummary(message)
        SpaceVerticalXSmall()
        AgentDebugSection(
            sectionKey = "message-" + message.id + "-fields",
            title = stringResource(AiImplRes.string.ai_debug_fields),
            summary = stringResource(AiImplRes.string.ai_debug_field_count, fields.size),
        ) {
            fields.forEachIndexed { index, field ->
                if (index > 0) SpaceVerticalXSmall()
                AgentDebugField(label = field.first, value = field.second)
            }
        }
    }
}

/**
 * 消息摘要区：展示消息的可读内容与工具结果摘要。
 *
 * 各字段独立折叠，标题行保留首行摘要或字符数量，避免长正文直接铺满列表。
 *
 * @param message 消息行
 * @author Joker.X
 */
@Composable
private fun AgentDebugMessageSummary(message: AiMessageEntity) {
    val content = message.content.takeIf { it.isNotBlank() }
    val reasoning = message.reasoningContent.takeIf { it.isNotBlank() }
    if (content != null) {
        AgentDebugSection(
            sectionKey = "message-" + message.id + "-content",
            title = stringResource(AiImplRes.string.ai_debug_content),
            summary = content.lineSequence().firstOrNull { line -> line.isNotBlank() }?.trim().orEmpty()
                .take(80),
        ) {
            AppText(text = content, level = AppTextLevel.CAPTION)
        }
        SpaceVerticalXSmall()
    }
    if (reasoning != null) {
        AgentDebugSection(
            sectionKey = "message-" + message.id + "-reasoning",
            title = stringResource(AiImplRes.string.ai_debug_reasoning),
            summary = AgentDebugFormatter.formatCharCount(reasoning.length),
        ) {
            AppText(text = reasoning, level = AppTextLevel.CAPTION)
        }
        SpaceVerticalXSmall()
    }
    if (message.type == AiMessageTypes.TOOL) {
        message.toolName?.takeIf { it.isNotBlank() }?.let { toolName ->
            AgentDebugSection(
                sectionKey = "message-" + message.id + "-tool",
                title = stringResource(AiImplRes.string.ai_debug_tool_name),
                summary = toolName,
            ) {
                AgentDebugField(
                    label = stringResource(AiImplRes.string.ai_debug_tool_name),
                    value = toolName,
                )
                message.toolStatus?.takeIf { it.isNotBlank() }?.let { status ->
                    SpaceVerticalXSmall()
                    AgentDebugField(
                        label = stringResource(AiImplRes.string.ai_debug_tool_status),
                        value = status,
                    )
                }
                message.argumentsSummary?.takeIf { it.isNotBlank() }?.let { arguments ->
                    SpaceVerticalXSmall()
                    AgentDebugLabeledBlock(
                        label = stringResource(AiImplRes.string.ai_debug_tool_args),
                        text = AgentDebugFormatter.formatPayload(arguments),
                        level = AppTextLevel.CAPTION,
                    )
                }
                message.resultSummary?.takeIf { it.isNotBlank() }?.let { result ->
                    SpaceVerticalXSmall()
                    AgentDebugLabeledBlock(
                        label = stringResource(AiImplRes.string.ai_debug_tool_result),
                        text = AgentDebugFormatter.formatPayload(result),
                        level = AppTextLevel.CAPTION,
                    )
                }
            }
        }
    }
}

/**
 * 消息类型中文名称。
 *
 * @param type 消息类型
 * @return 中文名称，未知类型原样返回
 * @author Joker.X
 */
@Composable
private fun messageTypeLabel(type: String): String {
    val resId = when (type) {
        AiMessageTypes.USER -> AiImplRes.string.ai_debug_type_user
        AiMessageTypes.ASSISTANT -> AiImplRes.string.ai_debug_type_assistant
        AiMessageTypes.THINKING -> AiImplRes.string.ai_debug_type_thinking
        AiMessageTypes.TOOL -> AiImplRes.string.ai_debug_type_tool
        AiMessageTypes.TOOL_SUMMARY -> AiImplRes.string.ai_debug_type_tool_summary
        AiMessageTypes.SYSTEM_NOTICE -> AiImplRes.string.ai_debug_type_system_notice
        else -> return type
    }
    return stringResource(resId)
}

/**
 * 消息状态中文名称。
 *
 * @param status 消息状态
 * @return 中文名称，未知状态原样返回
 * @author Joker.X
 */
@Composable
private fun messageStatusLabel(status: String): String {
    val resId = when (status) {
        AiMessageStatuses.DONE -> AiImplRes.string.ai_debug_status_done
        AiMessageStatuses.STREAMING -> AiImplRes.string.ai_debug_status_streaming
        AiMessageStatuses.FAILED -> AiImplRes.string.ai_debug_status_failed
        else -> return status
    }
    return stringResource(resId)
}

/**
 * 消息类型对应的标签色调。
 *
 * @param type 消息类型
 * @return 标签色调
 * @author Joker.X
 */
private fun messageTypeTone(type: String): AppTagTone = when (type) {
    AiMessageTypes.USER -> AppTagTone.PRIMARY
    AiMessageTypes.THINKING -> AppTagTone.WARNING
    AiMessageTypes.SYSTEM_NOTICE -> AppTagTone.WARNING
    AiMessageTypes.ASSISTANT, AiMessageTypes.TOOL, AiMessageTypes.TOOL_SUMMARY -> AppTagTone.NEUTRAL
    else -> AppTagTone.NEUTRAL
}

/**
 * 消息状态对应的标签色调。
 *
 * @param status 消息状态
 * @return 标签色调
 * @author Joker.X
 */
private fun messageStatusTone(status: String): AppTagTone = when (status) {
    AiMessageStatuses.DONE -> AppTagTone.SUCCESS
    AiMessageStatuses.STREAMING -> AppTagTone.PRIMARY
    AiMessageStatuses.FAILED -> AppTagTone.DANGER
    else -> AppTagTone.NEUTRAL
}

/** 当前对话调试页浅色预览。 */
@ScreenPreview
@Composable
private fun AgentDebugScreenPreview() {
    AppTheme {
        AgentDebugScreen(
            conversation = AiConversation(
                id = "preview-conversation",
                title = "调试当前对话",
                createdAt = 0,
                updatedAt = 0,
                messageCount = 2,
            ),
            conversationId = "preview-conversation",
            messages = previewMessages(),
            traces = previewTraces(),
            rounds = AgentDebugDetails.rounds(previewTraces()),
            messageFields = previewMessages().associate {
                message -> message.id to AgentDebugFormatter.messageFields(message)
            },
        )
    }
}

/** 当前对话调试页深色预览。 */
@ScreenPreviewDark
@Composable
private fun AgentDebugScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AgentDebugScreen(
            conversation = AiConversation(
                id = "preview-conversation",
                title = "调试当前对话",
                createdAt = 0,
                updatedAt = 0,
                messageCount = 2,
            ),
            conversationId = "preview-conversation",
            messages = previewMessages(),
            traces = previewTraces(),
            rounds = AgentDebugDetails.rounds(previewTraces()),
            messageFields = previewMessages().associate {
                message -> message.id to AgentDebugFormatter.messageFields(message)
            },
        )
    }
}

/**
 * 构造预览消息行。
 *
 * @return 预览消息列表
 * @author Joker.X
 */
private fun previewMessages(): List<AiMessageEntity> = listOf(
    AiMessageEntity(
        id = "preview-user",
        conversationId = "preview-conversation",
        sortIndex = 0,
        type = AiMessageTypes.USER,
        content = "把手机亮度调低一点",
        status = AiMessageStatuses.DONE,
        createdAt = 0,
    ),
    AiMessageEntity(
        id = "preview-tool",
        conversationId = "preview-conversation",
        sortIndex = 1,
        type = AiMessageTypes.TOOL,
        toolCallId = "call-1",
        toolName = "set_brightness",
        toolStatus = "succeeded",
        argumentsSummary = "{\"level\":20}",
        resultSummary = "{\"ok\":true}",
        contentJson = "{\"ok\":true}",
        status = AiMessageStatuses.DONE,
        createdAt = 0,
    ),
)

/**
 * 构造预览运行记录。
 *
 * @return 预览记录列表
 * @author Joker.X
 */
private fun previewTraces(): List<AgentDebugTrace.Record> = listOf(
    AgentDebugTrace.Record(
        sequence = 1,
        timestamp = 0,
        round = 1,
        kind = AgentDebugTrace.Kind.REQUEST,
        title = "第 1 轮请求",
        detail = "{\"model\":\"gemma-4-e2b\",\"messages\":[]}",
    ),
)
