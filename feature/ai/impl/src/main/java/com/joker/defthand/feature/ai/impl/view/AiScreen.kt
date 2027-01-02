package com.joker.defthand.feature.ai.impl.view

import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.tts.AiTtsState
import com.joker.defthand.core.tts.AiTtsTextParser
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.ai.impl.component.AiMessageAnimationTracker
import com.joker.defthand.feature.ai.impl.contract.AiChatScreenContract
import com.joker.defthand.feature.ai.impl.contract.AiChatScreenContractAdapter
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.contract.AiComposerContractAdapter
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.state.AiUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiChatReadingPositions
import com.joker.defthand.feature.ai.impl.viewmodel.AiViewModel
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/**
 * AI 模式页面路由入口。
 *
 * 只构造页面契约并交给页面层，状态收集与滚动跟随由页面负责。
 *
 * @param topInset 首页共用顶栏高度
 * @param imeEnabled 是否响应键盘高度
 * @author Joker.X
 */
@Composable
fun AiRoute(
    topInset: Dp = 0.dp,
    imeEnabled: Boolean = true,
) {
    val viewModel: AiViewModel = hiltViewModel()
    // 仅在路由挂载期间接收转存表单请求。
    LaunchedEffect(viewModel) {
        viewModel.traceDrafts.collect { draft ->
            showTraceSelectionSheet(draft) { selected -> viewModel.saveSelection(draft, selected) }
        }
    }
    // 页面契约：把 ViewModel 收窄为页面实际读取的状态与动作。
    val contract = remember(viewModel) { AiChatScreenContractAdapter(viewModel) }
    // 输入胶囊契约：模型、输入草稿与运行统计。
    val composerContract = remember(viewModel) { AiComposerContractAdapter(viewModel) }
    AiScreen(
        contract = contract,
        readingPositions = viewModel.readingPositions,
        composerContract = composerContract,
        topInset = topInset,
        imeEnabled = imeEnabled,
    )
}

/**
 * AI 模式页面骨架。
 *
 * 逐项收集页面契约暴露的状态，负责滚动跟随、朗读生命周期与页面级弹层；
 * 成功状态的业务布局交给 [AiScreenContent]。
 *
 * @param contract 页面契约
 * @param readingPositions 会话阅读位置
 * @param composerContract 输入胶囊契约
 * @param topInset 首页共用顶栏高度
 * @param imeEnabled 是否响应键盘高度
 * @author Joker.X
 */
@Composable
internal fun AiScreen(
    contract: AiChatScreenContract,
    readingPositions: AiChatReadingPositions,
    composerContract: AiComposerContract,
    topInset: Dp = 0.dp,
    imeEnabled: Boolean = true,
) {
    // 页面阶段：加载、成功、空内容或失败。
    val uiState by contract.uiState.collectAsStateWithLifecycle()
    // 会话消息列表：用户消息与助手气泡。
    val entries by contract.messages.collectAsStateWithLifecycle()
    // 当前运行阶段：驱动停止、暂停与等待审批入口。
    val runPhase by contract.runPhase.collectAsStateWithLifecycle()
    // 当前会话标识：切换会话时重置列表动画与朗读。
    val conversationId by contract.currentConversationId.collectAsStateWithLifecycle()
    // 最后一次运行的推荐回复：贴底时把它带入视野。
    val replySuggestions by contract.replySuggestions.collectAsStateWithLifecycle()
    // 生图卡片操作的一次性提示。
    val imageGenNotice by contract.imageGenNotice.collectAsStateWithLifecycle()

    val density = LocalDensity.current
    // 组合期只捕获 insets 实例，动画值在协程里读取，避免键盘动画每帧重组整页。
    val imeActual = WindowInsets.ime
    val imeTarget = WindowInsets.imeAnimationTarget
    // 键盘实际可见性：控制玻璃层与返回键，键盘完全收起后才变化。
    var imeVisible by remember { mutableStateOf(false) }
    // 键盘目标可见性：动画开始时即切换，输入框随键盘收起动画同步折叠，与旧交互一致。
    var imeTargetVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeEnabled, imeActual, imeTarget) {
        if (!imeEnabled) {
            imeVisible = false
            imeTargetVisible = false
            return@LaunchedEffect
        }
        snapshotFlow {
            (imeActual.getBottom(density) > 0) to (imeTarget.getBottom(density) > 0)
        }
            .distinctUntilChanged()
            .collect { (visible, targetVisible) ->
                imeVisible = visible
                imeTargetVisible = targetVisible
            }
    }
    val focusManager = LocalFocusManager.current
    // 悬浮输入框的实际高度，用于给列表预留底部空间。
    var composerHeight by remember { mutableIntStateOf(0) }
    val composerReserve = with(density) { composerHeight.toDp() }
    // 键盘弹出时按返回键先收起键盘，而不是直接退出页面。
    BackHandler(enabled = imeEnabled && imeVisible) { focusManager.clearFocus() }
    // 会话标识先于异步历史返回，以消息首键区分真正挂载的列表，避免旧消息触发新会话定位。
    val firstKey = entries.firstOrNull()?.key
    val tailKey = entries.lastOrNull()?.key
    val owner = remember(firstKey) { conversationId }
    val restored = remember(firstKey) { readingPositions.restore(owner, entries.size) }
    val listState = remember(firstKey) {
        LazyListState(restored?.index ?: entries.lastIndex.coerceAtLeast(0), restored?.offset ?: 0)
    }
    DisposableEffect(listState) {
        // 绑定列表创建时所属的会话，切换时不能用目标会话标识覆盖来源位置。
        onDispose {
            if (firstKey != null && listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val position = if (listState.canScrollForward) {
                    AiChatReadingPositions.Position(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                } else null
                readingPositions.save(owner, position)
            }
        }
    }
    val scope = rememberCoroutineScope()
    // 应用启动与会话切换共享首屏动画，空列表不消耗首次展示机会。
    val view = LocalView.current
    var lastSelection by remember { mutableStateOf(conversationId) }
    val switched = remember(conversationId) { lastSelection != conversationId }
    val firstPresentation = remember(listState) { !readingPositions.hasPresentedMessages }
    var awaitingViewport by remember(listState) {
        mutableStateOf(
            (firstPresentation || switched) && owner == conversationId && entries.firstOrNull()?.fromHistory == true,
        )
    }
    // 实时新增只按本批次计数，流式正文更新不产生新的入场机会。
    val previousSize = remember(conversationId) { mutableIntStateOf(entries.size) }
    val animationTracker = remember(listState, previousSize, entries.size, tailKey) {
        AiMessageAnimationTracker(entries, previousSize.intValue, switching = awaitingViewport)
    }
    SideEffect {
        lastSelection = conversationId
        previousSize.intValue = entries.size
        awaitingViewport = false
    }
    // 是否贴近底部：以「末项底部距离视口底部」的余量判定，轻微滑动不会立刻弹出回到底部入口。
    var atBottom by remember(listState) { mutableStateOf(restored == null) }
    LaunchedEffect(animationTracker) {
        if (animationTracker.switching) {
            // 等待贴底或阅读锚点完成布局，只截取一次，避免上翻时新进入视口的历史消息补播。
            try {
                // 系统启动页可阻止窗口绘制，首屏动画必须等到实际绘制后开始。
                if (firstPresentation) view.awaitChatDraw() else withFrameNanos { }
                val items = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
                readingPositions.markPresented()
                animationTracker.captureViewport(items.mapTo(mutableSetOf()) { it.key })
            } finally {
                animationTracker.captureViewport(emptySet())
            }
            return@LaunchedEffect
        }
        if (firstKey != null) readingPositions.markPresented()
        // 浏览历史时收到的屏外回复不参与入场，主动发送的问题仍随列表定位。
        if (!animationTracker.sentQuestion && (!atBottom || listState.lastScrolledBackward)) {
            animationTracker.expire()
        } else {
            animationTracker.awaitPlacement {
                listState.layoutInfo.visibleItemsInfo.any { it.key == tailKey }
            }
        }
    }
    LaunchedEffect(listState) {
        val slopPx = with(density) { BOTTOM_SLOP.toPx() }
        snapshotFlow { listState.isNearBottom(slopPx) }
            .distinctUntilChanged()
            .collectLatest { nearBottom ->
                // 离开底部需要停留一段时间才切换，避免快速滚动时按钮闪烁。
                if (!nearBottom) delay(BOTTOM_SETTLE_MILLIS)
                atBottom = nearBottom
            }
    }
    // 朗读状态：可用性决定是否显示喇叭，正在朗读的消息与句子决定高亮。
    val tts = contract.ttsController
    val ttsAvailability by (tts?.available ?: flowOf<Boolean?>(null)).collectAsStateWithLifecycle(null)
    // 只有引擎明确不可用时才隐藏喇叭，初始化期间保持可见。
    val ttsAvailable = ttsAvailability != false
    val ttsActiveId by (tts?.activeMessageId ?: flowOf(null)).collectAsStateWithLifecycle(null)
    val ttsState by (tts?.state ?: flowOf(AiTtsState.IDLE)).collectAsStateWithLifecycle(AiTtsState.IDLE)
    val ttsSentenceIndex by (tts?.currentSentence ?: flowOf(0)).collectAsStateWithLifecycle(0)
    // 当前朗读句子的文本，用于在正文里定位高亮。
    val ttsSpokenText = remember(ttsActiveId, ttsSentenceIndex, entries) {
        val active = entries.firstOrNull { entry ->
            entry is AiChatEntry.Assistant && entry.key == ttsActiveId
        } as? AiChatEntry.Assistant ?: return@remember null
        AiTtsTextParser.parse(active.body.text).sentences.getOrNull(ttsSentenceIndex)?.text
    }
    // 退到后台或切换会话时停止朗读，避免后台持续发声。
    LaunchedEffect(tts) { tts?.prepare() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { tts?.stop() }
    LaunchedEffect(conversationId) { tts?.stop() }
    // 首次进入只补齐末项高度，恢复阅读位置时不滚动。发送、运行阶段和建议条共用一个滚动任务。
    val hasSuggestions = replySuggestions.hasContent
    var positionedTail by remember(listState) { mutableStateOf<String?>(null) }
    LaunchedEffect(listState, conversationId, tailKey, runPhase, hasSuggestions) {
        // 目标历史尚未返回时，原列表保持阅读位置。
        if (tailKey == null || owner != conversationId) return@LaunchedEffect
        val initial = positionedTail == null
        val sent = positionedTail != tailKey && animationTracker.sentQuestion
        positionedTail = tailKey
        if (initial && restored != null) return@LaunchedEffect
        // 按钮显隐含防抖，滚动决策还需直接检查最近一次滚动方向。
        if (!initial && !sent && (!atBottom || listState.lastScrolledBackward)) {
            return@LaunchedEffect
        }
        // 等待列表接收新增条目，用户开始翻阅后不再追赶底部。
        if (!initial) withFrameNanos { }
        if (listState.isScrollInProgress) return@LaunchedEffect
        listState.scrollToBottom(animate = !initial)
        // Markdown 完成排版时末项可能增高。仅观察布局变化，手势或其他滚动一开始即退出。
        snapshotFlow {
            if (listState.isScrollInProgress || listState.lastScrolledBackward) null
            else listState.bottomOverflow()
        }.takeWhile { it != null }.collect { overflow ->
            if (overflow != null && overflow > 0) listState.scrollBy(overflow.toFloat())
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    // 页面级失败以 Snackbar 呈现，不打断已有对话内容。
    val errorMessage = (uiState as? AiUiState.Error)?.message
    // 键盘收起即释放焦点：否则切到后台再回来会重新拉起键盘。
    LaunchedEffect(imeVisible) {
        if (!imeVisible) focusManager.clearFocus()
    }
    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(errorMessage)
        }
    }
    LaunchedEffect(imageGenNotice) {
        val notice = imageGenNotice
        if (!notice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(notice)
            contract.onConsumeImageGenNotice()
        }
    }
    // 输入被接受后收起键盘，避免面板遮挡刚发送的消息。
    val sendTask: (List<AiComposerAttachment>) -> Boolean = { attachments ->
        val accepted = contract.onSend(attachments)
        if (accepted) focusManager.clearFocus()
        accepted
    }
    // 顶部栏由首页容器统一提供，本页只渲染内容。
    AppScaffold(
        showBackIcon = false,
        contentShouldConsumePadding = true,
        useLargeTopBar = false,
        // 顶部栏由首页容器统一持有，滚动联动在容器层注册；本页自绘对话列表，重复注册会让滚动位移翻倍。
        nestedScrollInScaffold = false,
        snackbarHostState = snackbarHostState,
    ) { paddingValues ->
        AiScreenContent(
            entries = entries,
            contract = contract,
            composerContract = composerContract,
            viewport = AiChatViewport(
                topInset = topInset,
                contentTopPadding = paddingValues.calculateTopPadding(),
                imeTargetVisible = imeTargetVisible,
                composerReserve = composerReserve,
                imeEnabled = imeEnabled,
            ),
            scroll = AiChatScroll(
                listState = listState,
                atBottom = atBottom,
                animationTracker = animationTracker,
            ),
            tts = AiTtsPlayback(
                available = ttsAvailable,
                activeId = ttsActiveId,
                state = ttsState,
                spokenText = ttsSpokenText,
            ),
            onSend = sendTask,
            onComposerHeightChange = { height -> composerHeight = height },
            onJumpToBottom = {
                scope.launch { listState.scrollToBottom(animate = true) }
            },
            onLocateTtsMessage = {
                val index = entries.indexOfFirst { entry -> entry.key == ttsActiveId }
                if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
            },
        )
    }
}

/**
 * 等待承载聊天列表的窗口完成一次绘制，避免启动页遮挡消息入场动画。
 */
private suspend fun View.awaitChatDraw() {
    val drawn = CompletableDeferred<Unit>()
    val observer = viewTreeObserver
    val listener = ViewTreeObserver.OnDrawListener {
        // 绘制回调期间禁止移除监听，投递到主线程下一次消息处理。
        post { drawn.complete(Unit) }
    }
    observer.addOnDrawListener(listener)
    try {
        invalidate()
        drawn.await()
    } finally {
        if (observer.isAlive) observer.removeOnDrawListener(listener)
    }
}

/**
 * 判断列表是否贴近底部。
 *
 * 末项仍在视口内且其底部与视口底部的距离不超过 [slopPx] 时视为贴底；
 * 后面还有未进入视口的条目时直接判定为离开底部。
 *
 * @param slopPx 允许的距离余量（像素）
 * @return 是否贴近底部
 * @author Joker.X
 */
private fun LazyListState.isNearBottom(slopPx: Float): Boolean {
    val info = layoutInfo
    val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return true
    if (lastVisible.index < info.totalItemsCount - 1) return false
    val bottomGap = lastVisible.offset + lastVisible.size + info.afterContentPadding - info.viewportEndOffset
    return bottomGap <= slopPx
}

/**
 * 滚动到对话列表真正的底部。
 *
 * 只滚动到末项会把末项顶部对齐视口顶部，长消息因此停在半途；
 * 末项进入视口后补齐超出视口的高度与底部内边距。
 *
 * @param animate 是否使用平滑滚动
 * @author Joker.X
 */
private suspend fun LazyListState.scrollToBottom(animate: Boolean) {
    val lastIndex = layoutInfo.totalItemsCount - 1
    if (lastIndex < 0) return
    if (layoutInfo.visibleItemsInfo.lastOrNull()?.index != lastIndex) {
        if (animate) animateScrollToItem(lastIndex) else scrollToItem(lastIndex)
    }
    val overflow = bottomOverflow()
    if (overflow > 0) scrollBy(overflow.toFloat())
}

/**
 * 计算末项及底部留白超出视口的距离。
 *
 * @return 需要向下滚动的像素量，末项不在视口时为零
 */
private fun LazyListState.bottomOverflow(): Int {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return 0
    if (last.index != info.totalItemsCount - 1) return 0
    return (last.offset + last.size + info.afterContentPadding - info.viewportEndOffset).coerceAtLeast(0)
}

/** 底部判定防抖时长（毫秒）。 */
private const val BOTTOM_SETTLE_MILLIS = 500L

/** 距底部仍视为贴底的余量。 */
private val BOTTOM_SLOP = 24.dp

/** 朗读播放条或消息进入动画时长（毫秒）。 */
internal const val ANIM_MILLIS = 300