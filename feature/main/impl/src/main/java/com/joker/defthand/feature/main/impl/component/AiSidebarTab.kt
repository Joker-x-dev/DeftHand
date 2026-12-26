package com.joker.defthand.feature.main.impl.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.joker.defthand.core.ui.component.list.MultiSelectionState
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.list.rememberMultiSelectionState
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppCheckboxPreference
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

/** 卡片内会话行收起动画时长，与列表行显隐动画保持一致。 */
private const val SidebarRowExitDurationMillis = 400L

/** 侧边抽屉会话列表的单次分页条数，分组、搜索结果与多选列表共用。 */
private const val AiSidebarPageSize = 10

/**
 * AI 模式侧边抽屉的会话交互状态。
 *
 * 集中保存长按菜单目标、重命名输入、删除确认、时间分组基准、分页上限与多选状态，
 * 供抽屉列表条目与对话框共享，避免状态随单个条目回收而丢失。
 *
 * @param selection 批量操作的多选状态，键为会话标识
 * @author Joker.X
 */
@Stable
class AiSidebarState internal constructor(
    /** 批量操作的多选状态，键为会话标识。 */
    internal val selection: MultiSelectionState<String>,
) {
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

    /** 各分组已展开的会话条数上限，键为分组稳定标识。 */
    internal val groupLimits = mutableStateMapOf<String, Int>()

    /** 搜索结果的已展开条数上限。 */
    internal var searchLimit by mutableIntStateOf(AiSidebarPageSize)

    /** 多选列表的已展开条数上限。 */
    internal var batchLimit by mutableIntStateOf(AiSidebarPageSize)

    /** 待批量删除确认的会话，非空时展开批量删除确认对话框。 */
    internal var batchDeleteTargets by mutableStateOf<List<AiConversation>>(emptyList())

    /** 是否处于多选态，由分组标题的多选入口进入，退出或切换场景后关闭。 */
    internal var batchSelecting by mutableStateOf(false)

    /**
     * 读取分组已展开的会话条数上限。
     *
     * @param key 分组标识
     * @return 分组当前展示的会话条数上限
     */
    internal fun groupLimit(key: AiSidebarGroupKey): Int = groupLimits[key.stableKey] ?: AiSidebarPageSize

    /**
     * 追加加载分组下一批会话。
     *
     * @param key 分组标识
     */
    internal fun loadMoreGroup(key: AiSidebarGroupKey) {
        groupLimits[key.stableKey] = groupLimit(key) + AiSidebarPageSize
    }

    /** 清空多选状态并重置批量列表分页。 */
    internal fun clearSelection() {
        selection.clear()
        batchSelecting = false
        batchLimit = AiSidebarPageSize
        batchDeleteTargets = emptyList()
    }

    /** 进入多选态并重置批量列表分页。 */
    internal fun enterSelection() {
        selection.clear()
        batchSelecting = true
        batchLimit = AiSidebarPageSize
        batchDeleteTargets = emptyList()
    }

    /** 重置搜索结果的已展开条数上限。 */
    internal fun resetSearchLimit() {
        searchLimit = AiSidebarPageSize
    }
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
    val selection = rememberMultiSelectionState<String>()
    val state = remember(selection) { AiSidebarState(selection) }
    LaunchedEffect(state) {
        while (true) {
            delay(TimeRefreshIntervalMillis)
            state.now = System.currentTimeMillis()
        }
    }
    return state
}

/**
 * 卡片内会话行声明。
 *
 * @property conversation 会话数据
 * @property expanded 是否处于展开状态，离场行为 false
 * @author Joker.X
 */
private data class AiSidebarRow(
    val conversation: AiConversation,
    val expanded: Boolean,
)

/**
 * 侧边抽屉卡片内会话行的显隐状态。
 *
 * 记录上一帧的声明顺序与正在收起的离场会话，使会话在置顶、删除或筛选变化时保留在
 * 原位置播放收起动画，动画结束后再移除声明。
 *
 * @author Joker.X
 */
@Stable
private class AiSidebarRowRetainer {
    /** 上一帧可见的会话，用于识别本帧离场的行。 */
    private var visible: List<AiConversation> = emptyList()

    /** 正在播放收起动画的离场会话。 */
    private var exiting: List<AiConversation> = emptyList()

    /** 上一帧声明的行标识顺序，用于把离场行保留在原位置。 */
    private var declaredOrder: List<String> = emptyList()

    /** 退场行清理后的重组计数。 */
    private var revision by mutableIntStateOf(0)

    /**
     * 计算当前帧需要声明的会话行。
     *
     * 当前可见行展开；本帧消失的行保持收起状态并留在原声明位置，重新出现的会话恢复展开。
     *
     * @param conversations 当前可见会话
     * @return 按声明顺序排列的会话行
     */
    fun rowsFor(conversations: List<AiConversation>): List<AiSidebarRow> {
        // 读取版本号以在退场行清理后触发重组。
        @Suppress("UNUSED_VARIABLE")
        val currentRevision = revision
        val visibleIds = conversations.mapTo(HashSet()) { it.id }
        // 本帧离场与尚未完成收起的会话合并为退场列表，重新出现的会话不再保留退场状态。
        val leaving = visible.filter { it.id !in visibleIds }
        val stillExiting = exiting.filter { it.id !in visibleIds }
        exiting = (leaving + stillExiting).distinctBy { it.id }
        visible = conversations
        // 离场行按上次声明顺序插回原位置：锚点为它之后的首个可见行，没有锚点时排到末尾。
        val visibleIndex = conversations.withIndex().associate { it.value.id to it.index }
        val exitingByAnchor = exiting.map { conversation ->
            val previousIndex = declaredOrder.indexOf(conversation.id)
            val anchorId = declaredOrder.drop(previousIndex + 1).firstOrNull { it in visibleIndex }
            val anchor = anchorId?.let { visibleIndex[it] } ?: conversations.size
            anchor to conversation
        }.groupBy({ it.first }, { it.second })
        val rows = mutableListOf<AiSidebarRow>()
        for (index in 0..conversations.size) {
            exitingByAnchor[index]?.forEach { conversation ->
                rows += AiSidebarRow(conversation = conversation, expanded = false)
            }
            if (index < conversations.size) {
                rows += AiSidebarRow(conversation = conversations[index], expanded = true)
            }
        }
        declaredOrder = rows.map { it.conversation.id }
        return rows
    }

    /**
     * 移除收起动画已结束的退场行。
     *
     * @param conversations 当前可见会话
     */
    fun prune(conversations: List<AiConversation>) {
        val visibleIds = conversations.mapTo(HashSet()) { it.id }
        val remaining = exiting.filter { it.id !in visibleIds }
        if (remaining.size != exiting.size) {
            exiting = remaining
            revision++
        }
    }
}

/**
 * 记住卡片内会话行的显隐状态。
 *
 * 数据变化当帧保留离场行并播放收起动画，动画结束后移除退场声明。
 *
 * @param conversations 当前可见会话
 * @return 需要声明的会话行
 * @author Joker.X
 */
@Composable
private fun rememberAiSidebarRows(conversations: List<AiConversation>): List<AiSidebarRow> {
    val retainer = remember { AiSidebarRowRetainer() }
    val rows = retainer.rowsFor(conversations)
    LaunchedEffect(conversations) {
        // 收起动画结束后移除退场行，避免残留行长期占用声明。
        delay(SidebarRowExitDurationMillis)
        retainer.prune(conversations)
    }
    return rows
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
        animatedPageItem("ai-sidebar-empty") { AiSidebarEmptyCard() }
        return
    }
    groups.forEach { group ->
        animatedPageItem("ai-sidebar-" + group.key.stableKey) {
            // 分组按页展示会话，超出部分通过卡片底部的展开更多行追加。
            val visibleConversations = group.conversations.take(state.groupLimit(group.key))
            val hasMore = visibleConversations.size < group.conversations.size
            // 会话行保留刚离场的行以播放收起动画，避免置顶、删除时行高直接跳变。
            val rows = rememberAiSidebarRows(visibleConversations)
            // 分组标题右侧提供多选入口，点击后进入批量选择模式。
            val multiSelectAction: (@Composable RowScope.() -> Unit)? = if (visibleConversations.isNotEmpty()) {
                {
                    AppCategoryTextButton(
                        text = stringResource(MainRes.string.ai_sidebar_multi_select),
                        onClick = { state.enterSelection() },
                    )
                }
            } else {
                null
            }
            // 分组标题与卡片共用一个条目，卡片底部留出分组间距，与列表分组规范一致。
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(
                    title = aiSidebarGroupTitle(group.key),
                    endWidget = multiSelectAction,
                )
                AppCard {
                    AppListGroup {
                        rows.forEach { row ->
                            animatedListItem(key = row.conversation.id, expanded = row.expanded) {
                                AiSidebarSessionItem(
                                    conversation = row.conversation,
                                    selected = row.conversation.id == currentId,
                                    expanded = row.expanded,
                                    state = state,
                                    onSelect = onSelect,
                                    onRename = onRename,
                                    onTogglePin = onTogglePin,
                                    onDelete = onDelete,
                                )
                            }
                        }
                        // 展开更多行在数据变化当帧收起，收起期间不再响应点击。
                        animatedListItem(
                            key = "ai-sidebar-load-more-" + group.key.stableKey,
                            expanded = hasMore,
                        ) {
                            AiSidebarLoadMoreRow(
                                enabled = hasMore,
                                onClick = { state.loadMoreGroup(group.key) },
                            )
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
        animatedPageItem("ai-sidebar-search-empty") { AiSidebarEmptyCard() }
        return
    }
    animatedPageItem("ai-sidebar-search") {
        // 搜索结果按页展示，超出部分通过卡片底部的展开更多行追加。
        val visibleConversations = conversations.take(state.searchLimit)
        val hasMore = visibleConversations.size < conversations.size
        // 筛选变化时保留离场行并播放收起动画，与分组卡片内的行动画一致。
        val rows = rememberAiSidebarRows(visibleConversations)
        AppCard {
            AppListGroup {
                rows.forEach { row ->
                    animatedListItem(key = row.conversation.id, expanded = row.expanded) {
                        AiSidebarSessionItem(
                            conversation = row.conversation,
                            selected = row.conversation.id == currentId,
                            expanded = row.expanded,
                            state = state,
                            onSelect = onSelect,
                            onRename = onRename,
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                        )
                    }
                }
                // 展开更多行在数据变化当帧收起，收起期间不再响应点击。
                animatedListItem(key = "ai-sidebar-search-load-more", expanded = hasMore) {
                    AiSidebarLoadMoreRow(
                        enabled = hasMore,
                        onClick = { state.searchLimit += AiSidebarPageSize },
                    )
                }
            }
        }
    }
}

/**
 * 输出 AI 模式多选态下的批量会话条目。
 *
 * 多选态把全部会话平铺到单张卡片，标题区承载已选数量与批量操作，行内使用复选框；
 * 会话按页展示，已选会话始终落在首批展示范围内，避免选中项被分页隐藏。
 *
 * @param conversations 全部会话列表
 * @param state 侧边抽屉会话交互状态
 * @author Joker.X
 */
fun LazyListScope.aiSidebarBatchItems(
    conversations: List<AiConversation>,
    state: AiSidebarState,
) {
    if (conversations.isEmpty()) {
        animatedPageItem("ai-sidebar-batch-empty") { AiSidebarEmptyCard() }
        return
    }
    animatedPageItem("ai-sidebar-batch") {
        val selectedKeys = state.selection.selectedKeys
        // 最后一个选中项所在的索引决定首批展示范围，保证选中项始终可见。
        val selectedTail = conversations.indexOfLast { it.id in selectedKeys } + 1
        val visibleConversations = conversations.take(maxOf(state.batchLimit, selectedTail))
        val hasMore = visibleConversations.size < conversations.size
        val rows = rememberAiSidebarRows(visibleConversations)
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(
                title = stringResource(MainRes.string.ai_sidebar_selected_count, selectedKeys.size),
                endWidget = {
                    if (selectedKeys.size < visibleConversations.size) {
                        AppCategoryTextButton(
                            text = stringResource(MainRes.string.ai_sidebar_select_all),
                            onClick = { state.selection.selectAll(visibleConversations.map { it.id }) },
                        )
                    }
                    if (selectedKeys.isNotEmpty()) {
                        AppCategoryTextButton(
                            text = stringResource(MainRes.string.ai_conversation_delete),
                            color = AppColors.error,
                            onClick = {
                                state.batchDeleteTargets = conversations.filter { it.id in selectedKeys }
                            },
                        )
                    }
                    AppCategoryTextButton(
                        text = stringResource(MainRes.string.ai_sidebar_exit_selection),
                        onClick = { state.clearSelection() },
                    )
                },
            )
            AppCard {
                AppListGroup {
                    rows.forEach { row ->
                        animatedListItem(key = row.conversation.id, expanded = row.expanded) {
                            AiSidebarBatchRow(
                                conversation = row.conversation,
                                checked = row.conversation.id in selectedKeys,
                                enabled = row.expanded,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        state.selection.select(row.conversation.id)
                                    } else {
                                        state.selection.deselectMany(listOf(row.conversation.id))
                                    }
                                },
                            )
                        }
                    }
                    animatedListItem(key = "ai-sidebar-batch-load-more", expanded = hasMore) {
                        AiSidebarLoadMoreRow(
                            enabled = hasMore,
                            onClick = { state.batchLimit += AiSidebarPageSize },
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

    // 批量删除二次确认：确认后逐个删除所选会话并退出多选态。
    val pendingBatchDelete = state.batchDeleteTargets
    AppConfirmDialog(
        show = pendingBatchDelete.isNotEmpty(),
        title = stringResource(MainRes.string.ai_conversation_delete_title),
        summary = stringResource(
            MainRes.string.ai_conversation_batch_delete_summary,
            pendingBatchDelete.size,
        ),
        confirmText = stringResource(MainRes.string.ai_conversation_delete),
        cancelText = stringResource(MainRes.string.ai_conversation_cancel),
        destructive = true,
        onDismissRequest = { state.batchDeleteTargets = emptyList() },
        onConfirm = {
            pendingBatchDelete.forEach { onDelete(it.id) }
            state.clearSelection()
        },
        onCancel = { state.batchDeleteTargets = emptyList() },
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
 * 会话卡片底部的展开更多行。
 *
 * 使用基础条目承载主题色文案与行首下箭头，不显示行尾箭头，提示还有未加载的会话；
 * 收起期间关闭点击，避免过期点击继续增加分页。
 *
 * @param enabled 是否响应点击
 * @param onClick 加载下一批会话回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarLoadMoreRow(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AppBasicComponent(
        title = stringResource(MainRes.string.ai_sidebar_load_more),
        titleColor = AppColors.primary,
        enabled = enabled,
        startAction = {
            CommonIcon(
                resId = CoreRes.drawable.ic_tabler_chevron_down,
                contentDescription = null,
                tint = AppColors.primary,
            )
        },
        onClick = onClick,
    )
}

/**
 * 多选态下的单个会话行。
 *
 * 选择态使用复选框行，行首图标与会话列表保持一致；收起中的离场行只保留静态标题，
 * 不接受勾选变更。
 *
 * @param conversation 会话数据
 * @param checked 是否已选中
 * @param enabled 是否接受勾选变更，离场行收起期间关闭交互
 * @param onCheckedChange 勾选变更回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarBatchRow(
    conversation: AiConversation,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    if (!enabled) {
        AppBasicComponent(
            title = conversation.title,
            insideMargin = SidebarPreferenceMargin,
        )
        return
    }
    AppCheckboxPreference(
        title = conversation.title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        startAction = {
            if (conversation.parentConversationId != null) {
                // 分支会话使用与普通会话同规格的分支图标。
                AppPreferenceIcon(CoreRes.drawable.ic_tabler_arrows_split_2)
            } else {
                AppPreferenceIcon(MainRes.drawable.ic_tabler_message)
            }
        },
        insideMargin = SidebarPreferenceMargin,
    )
}

/**
 * 侧边抽屉中的单个会话条目及其操作菜单。
 *
 * 条目与菜单包在同一容器内：菜单锚点取所在节点的窗口边界，因此从该条目正下方弹出；
 * 菜单由页面脚手架提供宿主，抽屉的宽度与变换不会裁剪菜单。
 *
 * @param conversation 会话数据
 * @param selected 是否为当前会话
 * @param expanded 是否处于展开状态，离场行收起期间不接受交互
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
    expanded: Boolean,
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
            enabled = expanded,
            onClick = { onSelect(conversation.id) },
            onLongClick = {
                state.actionTarget = conversation
            },
        )
        val pinned = conversation.pinnedAt != null
        // 仅在当前条目菜单展开时组合弹出层，避免每个会话行常驻 OverlayListPopup 的开销。
        if (expanded && state.actionTarget?.id == conversation.id) {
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
 * @param enabled 是否接受点击与长按，离场行收起期间关闭交互
 * @param onClick 点击回调
 * @param onLongClick 长按回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarSessionRow(
    conversation: AiConversation,
    selected: Boolean,
    enabled: Boolean = true,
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
            enabled = enabled,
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
