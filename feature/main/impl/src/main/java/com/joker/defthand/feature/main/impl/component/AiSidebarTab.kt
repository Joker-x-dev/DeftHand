package com.joker.defthand.feature.main.impl.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.main.api.preview.AiSidebarPreviewData
import kotlinx.coroutines.delay
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.main.api.R as MainRes

/** 分组时间基准的刷新间隔，分组粒度精确到自然日，按分钟刷新即可。 */
private const val TimeRefreshIntervalMillis = 60_000L

/**
 * AI 模式侧边抽屉的会话交互状态。
 *
 * 集中保存长按菜单目标、重命名输入、删除确认与时间分组基准，供抽屉列表条目与对话框共享，
 * 避免状态随单个条目回收而丢失。
 *
 * @author Joker.X
 */
@Stable
class AiSidebarState internal constructor() {
    /** 长按选中的会话，非空时展开该条目的操作菜单。 */
    internal var actionTarget by mutableStateOf<AiConversation?>(null)

    /** 正在重命名的会话，非空时展开重命名对话框。 */
    internal var renameTarget by mutableStateOf<AiConversation?>(null)

    /** 重命名输入框文本。 */
    internal var renameText by mutableStateOf("")

    /** 待删除确认的会话，非空时展开二次确认对话框。 */
    internal var deleteTarget by mutableStateOf<AiConversation?>(null)

    /** 时间分组的计算基准，定时刷新。 */
    internal var now by mutableLongStateOf(System.currentTimeMillis())
}

/**
 * 创建并记住 AI 模式侧边抽屉的会话交互状态。
 *
 * 状态创建后按固定间隔刷新分组时间基准，使跨天后的会话自动归入新的时间分组。
 *
 * @return 侧边抽屉会话交互状态
 * @author Joker.X
 */
@Composable
fun rememberAiSidebarState(): AiSidebarState {
    val state = remember { AiSidebarState() }
    LaunchedEffect(state) {
        while (true) {
            delay(TimeRefreshIntervalMillis)
            state.now = System.currentTimeMillis()
        }
    }
    return state
}

/**
 * 输出 AI 模式侧边抽屉的会话分组条目。
 *
 * 每个非空分组作为独立的懒加载条目，由分组标题与单张会话卡片组成；分组为空时输出空态卡片。
 *
 * @param groups 已按置顶与时间划分的会话分组
 * @param currentId 当前对话会话标识
 * @param state 侧边抽屉会话交互状态
 * @param onSelect 切换会话回调
 * @param onRename 重命名回调，参数为会话标识与新标题
 * @param onTogglePin 置顶开关回调，参数为会话标识与目标置顶状态
 * @param onDelete 删除回调
 * @author Joker.X
 */
fun LazyListScope.aiSidebarItems(
    groups: List<AiSidebarGroup>,
    currentId: String?,
    state: AiSidebarState,
    onSelect: (String) -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
) {
    if (groups.isEmpty()) {
        item(key = "ai-sidebar-empty") { AiSidebarEmptyCard() }
        return
    }
    groups.forEach { group ->
        item(key = "ai-sidebar-" + group.key.stableKey) {
            // 分组标题与卡片共用一个条目，卡片底部留出分组间距，与列表分组规范一致。
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = aiSidebarGroupTitle(group.key))
                AppCard {
                    AppListGroup {
                        group.conversations.forEach { conversation ->
                            item(key = conversation.id) {
                                AiSidebarSessionItem(
                                    conversation = conversation,
                                    selected = conversation.id == currentId,
                                    state = state,
                                    onSelect = onSelect,
                                    onRename = onRename,
                                    onTogglePin = onTogglePin,
                                    onDelete = onDelete,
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
 * 输出 AI 模式搜索态下的平铺会话条目。
 *
 * 搜索结果不分组，整张卡片作为单个懒加载条目；无结果时输出空态卡片。
 *
 * @param conversations 过滤后的会话列表
 * @param currentId 当前对话会话标识
 * @param state 侧边抽屉会话交互状态
 * @param onSelect 切换会话回调
 * @param onRename 重命名回调，参数为会话标识与新标题
 * @param onTogglePin 置顶开关回调，参数为会话标识与目标置顶状态
 * @param onDelete 删除回调
 * @author Joker.X
 */
fun LazyListScope.aiSidebarSearchItems(
    conversations: List<AiConversation>,
    currentId: String?,
    state: AiSidebarState,
    onSelect: (String) -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
) {
    if (conversations.isEmpty()) {
        item(key = "ai-sidebar-search-empty") { AiSidebarEmptyCard() }
        return
    }
    item(key = "ai-sidebar-search") {
        AppCard {
            AppListGroup {
                conversations.forEach { conversation ->
                    item(key = conversation.id) {
                        AiSidebarSessionItem(
                            conversation = conversation,
                            selected = conversation.id == currentId,
                            state = state,
                            onSelect = onSelect,
                            onRename = onRename,
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                        )
                    }
                }
            }
        }
    }
}

/**
 * AI 模式侧边抽屉的重命名与删除确认对话框。
 *
 * 对话框挂在抽屉页面根部而非单个列表条目内，条目滚出可视区域时对话框仍保持完整。
 *
 * @param state 侧边抽屉会话交互状态
 * @param onRename 重命名回调，参数为会话标识与新标题
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
fun AiSidebarDialogs(
    state: AiSidebarState,
    onRename: (String, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
) {
    // 退场动画期间目标可能已置空，先记录目标再交给按钮回调。
    val pendingRename = state.renameTarget
    AppInputDialog(
        show = pendingRename != null,
        value = state.renameText,
        onValueChange = { state.renameText = it },
        onDismissRequest = { state.renameTarget = null },
        title = stringResource(MainRes.string.ai_conversation_rename_title),
        label = stringResource(MainRes.string.ai_conversation_rename_field),
        confirmEnabled = state.renameText.isNotBlank(),
        onConfirm = { value ->
            commitRename(pendingRename, value, onRename) { state.renameTarget = null }
        },
        onCancel = { state.renameTarget = null },
    )

    // 删除二次确认：确认后由仓库连带清理消息与截图；删除不可恢复，按钮使用错误色。
    val pendingDelete = state.deleteTarget
    AppConfirmDialog(
        show = pendingDelete != null,
        title = stringResource(MainRes.string.ai_conversation_delete_title),
        summary = stringResource(MainRes.string.ai_conversation_delete_summary),
        confirmText = stringResource(MainRes.string.ai_conversation_delete),
        cancelText = stringResource(MainRes.string.ai_conversation_cancel),
        destructive = true,
        onDismissRequest = { state.deleteTarget = null },
        onConfirm = {
            pendingDelete?.let { onDelete(it.id) }
            state.deleteTarget = null
        },
        onCancel = { state.deleteTarget = null },
        options = AppDialogOptions(largeScreen = false),
    )
}

/**
 * 解析分组标题文案。
 *
 * 固定分组使用字符串资源，更早会话按年份与月份格式化。
 *
 * @param key 分组标识
 * @return 分组标题文案
 * @author Joker.X
 */
@Composable
private fun aiSidebarGroupTitle(key: AiSidebarGroupKey): String = when (key) {
    AiSidebarGroupKey.Pinned -> stringResource(MainRes.string.ai_sidebar_group_pinned)
    is AiSidebarGroupKey.Time -> when (key.bucket) {
        AiSidebarTimeBucket.TODAY -> stringResource(MainRes.string.ai_sidebar_group_today)
        AiSidebarTimeBucket.YESTERDAY -> stringResource(MainRes.string.ai_sidebar_group_yesterday)
        AiSidebarTimeBucket.LAST_7_DAYS -> stringResource(MainRes.string.ai_sidebar_group_last_7_days)
        AiSidebarTimeBucket.LAST_30_DAYS -> stringResource(MainRes.string.ai_sidebar_group_last_30_days)
    }
    is AiSidebarGroupKey.Month -> stringResource(
        MainRes.string.ai_sidebar_group_month,
        key.year,
        key.month,
    )
}

/**
 * 无会话时的空态卡片。
 *
 * @author Joker.X
 */
@Composable
private fun AiSidebarEmptyCard() {
    AppCard {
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
    }
}

/**
 * 侧边抽屉中的单个会话条目及其操作菜单。
 *
 * 条目与菜单包在同一容器内：菜单锚点取所在节点的窗口边界，因此从该条目正下方弹出；
 * 菜单由页面脚手架提供宿主，抽屉的宽度与变换不会裁剪菜单。
 *
 * @param conversation 会话数据
 * @param selected 是否为当前会话
 * @param state 侧边抽屉会话交互状态
 * @param onSelect 切换会话回调
 * @param onRename 重命名回调
 * @param onTogglePin 置顶开关回调
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarSessionItem(
    conversation: AiConversation,
    selected: Boolean,
    state: AiSidebarState,
    onSelect: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    AppBox(fillMaxWidth = false) {
        AiSidebarSessionRow(
            conversation = conversation,
            selected = selected,
            onClick = { onSelect(conversation.id) },
            onLongClick = { state.actionTarget = conversation },
        )
        val pinned = conversation.pinnedAt != null
        // 仅在当前条目菜单展开时组合弹出层，避免每个会话行常驻 OverlayListPopup 的开销。
        if (state.actionTarget?.id == conversation.id) {
            AppListPopup(
                show = true,
                onDismissRequest = { state.actionTarget = null },
                alignment = AppPopupAlignment.START,
                position = AppPopupPosition.DROPDOWN,
                groups = listOf(
                    AppDropdownGroup(
                        items = listOf(
                            AppDropdownItem(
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
                                onClick = {
                                    state.renameText = conversation.title
                                    state.renameTarget = conversation
                                    state.actionTarget = null
                                },
                            ),
                            AppDropdownItem(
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
                                onClick = {
                                    onTogglePin(conversation.id, !pinned)
                                    state.actionTarget = null
                                },
                            ),
                            AppDropdownItem(
                                text = stringResource(MainRes.string.ai_conversation_delete),
                                alert = true,
                                icon = { iconModifier ->
                                    CommonIcon(
                                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                                        contentDescription = null,
                                        modifier = iconModifier,
                                        size = null,
                                        tint = AppColors.error,
                                    )
                                },
                                onClick = {
                                    state.deleteTarget = conversation
                                    state.actionTarget = null
                                },
                            ),
                        ),
                    ),
                ),
            )
        }
    }
}

/**
 * 侧边抽屉中的单个会话条目。
 *
 * 使用 Miuix 的基础条目承载标题与选中态，长按进入重命名、置顶与删除操作。
 * 分支会话在行首展示分支图标以区分来源；会话标题由首条指令生成，长度不可控，
 * 抽屉为窄栏场景，标题固定单行并在超出时省略。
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
    // 长按与普通点击共用一套手势，避免长按后切换会话。
    AppBasicComponent(
        insideMargin = SidebarPreferenceMargin,
        startAction = {
            if (conversation.parentConversationId != null) {
                // 分支会话使用与普通会话同规格的分支图标。
                AppPreferenceIcon(CoreRes.drawable.ic_tabler_arrows_split_2)
            } else {
                AppPreferenceIcon(MainRes.drawable.ic_tabler_message)
            }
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
 * 预览包一层页面脚手架以提供弹出层宿主，并还原抽屉内的最终留白。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSidebarTabPreview() {
    AppTheme {
        val state = rememberAiSidebarState()
        AppScaffold(showBackIcon = false) { padding ->
            val groups = remember(AiSidebarPreviewData.conversations, state.now) {
                groupAiConversations(AiSidebarPreviewData.conversations, state.now)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                MiuixPageLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    edgeSpacing = false,
                    contentPadding = padding,
                ) {
                    aiSidebarItems(
                        groups = groups,
                        currentId = AiSidebarPreviewData.conversations.firstOrNull()?.id,
                        state = state,
                    )
                }
                AiSidebarDialogs(state = state, onRename = { _, _ -> }, onDelete = {})
            }
        }
    }
}
