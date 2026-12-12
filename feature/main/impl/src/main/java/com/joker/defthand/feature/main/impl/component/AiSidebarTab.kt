package com.joker.defthand.feature.main.impl.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.main.api.preview.AiSidebarPreviewData
import kotlinx.coroutines.delay
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.DropdownImpl
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.ListPopupColumn
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.window.WindowListPopup
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.ui.component.card.AppCard

/** 相对时间的刷新间隔，保证「N 分钟前」不会长期停留。 */
private const val TimeRefreshIntervalMillis = 30_000L

/**
 * AI 模式的侧边抽屉条目。
 *
 * 上半部分为功能入口（模型管理、定时任务、记忆与技能、浏览器），下半部分为会话记录；
 * 用户区、执行模式切换与底部动作由抽屉骨架统一渲染，搜索关键词由骨架下发。
 *
 * @param conversations 会话列表
 * @param currentId 当前对话会话标识
 * @param keyword 搜索关键词，用于过滤会话标题
 * @param onCreate 新建会话回调
 * @param onSelect 切换会话回调
 * @param onRename 重命名回调，参数为会话标识与新标题
 * @param onTogglePin 置顶开关回调，参数为会话标识与目标置顶状态
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
fun AiSidebarTab(
    conversations: List<AiConversation>,
    currentId: String?,
    keyword: String = "",
    onCreate: () -> Unit = {},
    onSelect: (String) -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
) {
    // 长按选中的会话，非空时展开该条目的操作菜单。
    var actionTarget by remember { mutableStateOf<AiConversation?>(null) }
    // 正在重命名的会话，非空时展开重命名对话框。
    var renameTarget by remember { mutableStateOf<AiConversation?>(null) }
    // 重命名输入框文本。
    var renameText by remember { mutableStateOf("") }
    // 待删除确认的会话，非空时展开二次确认对话框。
    var deleteTarget by remember { mutableStateOf<AiConversation?>(null) }
    // 相对时间的计算基准，定时刷新。
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(TimeRefreshIntervalMillis)
            now = System.currentTimeMillis()
        }
    }

    // 关键词按标题过滤，空关键词展示全部会话。
    val visible = if (keyword.isBlank()) {
        conversations
    } else {
        conversations.filter { it.title.contains(keyword, ignoreCase = true) }
    }

    // 条目区按卡片分组，与设置页保持同一视觉语言；卡片间距来自设计系统的垂直间距令牌。
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppCard {
            if (visible.isEmpty()) {
                AppBox(
                    contentAlignment = Alignment.Center,
                    padding = SpaceVerticalLarge,
                ) {
                    AppText(
                        text = stringResource(MainRes.string.ai_conversation_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
            } else {
                // 会话条目同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
                AppListGroup {
                    visible.forEach { conversation ->
                        item(key = conversation.id) {
                            // 会话条目与操作菜单包在同一容器内：菜单锚点取所在节点的窗口边界，
                            // 因此从该条目正下方弹出，而不是页面底部。
                            AppBox(fillMaxWidth = false) {
                                AiSidebarSessionRow(
                                    conversation = conversation,
                                    selected = conversation.id == currentId,
                                    onClick = { onSelect(conversation.id) },
                                    onLongClick = { actionTarget = conversation },
                                )
                                // 菜单宿主使用窗口层实现，抽屉的宽度与变换不会裁剪菜单。
                                WindowListPopup(
                                    show = actionTarget?.id == conversation.id,
                                    alignment = PopupPositionProvider.Align.Start,
                                    onDismissRequest = { actionTarget = null },
                                ) {
                                    val pinned = conversation.pinnedAt != null
                                    ListPopupColumn {
                                        DropdownImpl(
                                            item = DropdownItem(
                                                text = stringResource(MainRes.string.ai_conversation_rename),
                                                icon = { iconModifier ->
                                                    CommonIcon(
                                                        painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                                        contentDescription = null,
                                                        modifier = iconModifier,
                                                        size = null,
                                                        tint = AppColors.onSurfaceVariantSummary,
                                                    )
                                                },
                                            ),
                                            optionSize = 3,
                                            isSelected = false,
                                            index = 0,
                                            onSelectedIndexChange = {
                                                renameText = conversation.title
                                                renameTarget = conversation
                                                actionTarget = null
                                            },
                                        )
                                        DropdownImpl(
                                            item = DropdownItem(
                                                text = stringResource(
                                                    if (pinned) {
                                                        MainRes.string.ai_conversation_unpin
                                                    } else {
                                                        MainRes.string.ai_conversation_pin
                                                    },
                                                ),
                                                icon = { iconModifier ->
                                                    CommonIcon(
                                                        painter = painterResource(MainRes.drawable.ic_tabler_pin),
                                                        contentDescription = null,
                                                        modifier = iconModifier,
                                                        size = null,
                                                        tint = AppColors.onSurfaceVariantSummary,
                                                    )
                                                },
                                            ),
                                            optionSize = 3,
                                            isSelected = false,
                                            index = 1,
                                            onSelectedIndexChange = {
                                                onTogglePin(conversation.id, !pinned)
                                                actionTarget = null
                                            },
                                        )
                                        DropdownImpl(
                                            item = DropdownItem(
                                                text = stringResource(MainRes.string.ai_conversation_delete),
                                                icon = { iconModifier ->
                                                    CommonIcon(
                                                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                                                        contentDescription = null,
                                                        modifier = iconModifier,
                                                        size = null,
                                                        tint = AppColors.onSurfaceVariantSummary,
                                                    )
                                                },
                                            ),
                                            optionSize = 3,
                                            isSelected = false,
                                            index = 2,
                                            onSelectedIndexChange = {
                                                deleteTarget = conversation
                                                actionTarget = null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    // 退场动画期间目标可能已置空，先记录目标再交给按钮回调。
    val pendingRename = renameTarget
    AppInputDialog(
        show = pendingRename != null,
        value = renameText,
        onValueChange = { renameText = it },
        onDismissRequest = { renameTarget = null },
        title = stringResource(MainRes.string.ai_conversation_rename_title),
        label = stringResource(MainRes.string.ai_conversation_rename_field),
        confirmEnabled = renameText.isNotBlank(),
        onConfirm = { value ->
            commitRename(pendingRename, value, onRename) { renameTarget = null }
        },
        onCancel = { renameTarget = null },
    )

    // 删除二次确认：确认后由仓库连带清理消息与截图；删除不可恢复，按钮使用错误色。
    val pendingDelete = deleteTarget
    AppConfirmDialog(
        show = pendingDelete != null,
        title = stringResource(MainRes.string.ai_conversation_delete_title),
        summary = stringResource(MainRes.string.ai_conversation_delete_summary),
        confirmText = stringResource(MainRes.string.ai_conversation_delete),
        cancelText = stringResource(MainRes.string.ai_conversation_cancel),
        destructive = true,
        onDismissRequest = { deleteTarget = null },
        onConfirm = {
            pendingDelete?.let { onDelete(it.id) }
            deleteTarget = null
        },
        onCancel = { deleteTarget = null },
        options = AppDialogOptions(largeScreen = false),
    )
}

/**
 * 侧边抽屉中的单个会话条目。
 *
 * 使用 Miuix 的基础条目承载标题与选中态，长按进入重命名、置顶与删除操作。
 * 会话标题由首条指令生成，长度不可控，抽屉为窄栏场景，标题固定单行并在超出时省略。
 *
 * @param conversation 会话数据
 * @param selected 是否为当前会话
 * @param onClick 点击回调
 * @param onLongClick 长按回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarSessionRow(
    conversation: AiConversation,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    // 列表行使用 interactionSource 参数，AppBasicComponent 未暴露该能力，保留 COUI BasicComponent。
    BasicComponent(
        insideMargin = SidebarPreferenceMargin,
        // 与自定义手势共用同一个交互源，按压反馈由 Miuix 指示器绘制。
        interactionSource = interactionSource,
        startAction = {
            CommonIcon(
                painter = painterResource(MainRes.drawable.ic_tabler_message),
                contentDescription = null,
                size = SizeIconEntry,
            )
        },
        modifier = Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        ),
    ) {
        // 标题沿用基础条目的标题字号与字重，限制单行，超出宽度以省略号截断。
        AppText(
            text = conversation.title,
            style = AppTextStyles.headline1,
            fontWeight = FontWeight.Medium,
            color = if (selected) AppColors.primary else AppColors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 提交重命名并关闭对话框。
 *
 * 标题为空白或会话已失效时不提交，避免写入无效标题。
 *
 * @param target 被重命名的会话
 * @param title 输入的新标题
 * @param onRename 重命名回调
 * @param onDismiss 提交后的关闭回调
 * @author Joker.X
 */
private fun commitRename(
    target: AiConversation?,
    title: String,
    onRename: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val trimmed = title.trim()
    if (target != null && trimmed.isNotEmpty()) {
        onRename(target.id, trimmed)
    }
    onDismiss()
}

/**
 * AI 模式抽屉条目浅色 + 深色预览。
 *
 * 预览包一层常规页面左右边距与底色，还原抽屉内的最终留白。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSidebarTabPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.background),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceVerticalLarge,
        ) {
            AiSidebarTab(
                conversations = AiSidebarPreviewData.conversations,
                currentId = AiSidebarPreviewData.conversations.firstOrNull()?.id,
            )
        }
    }
}