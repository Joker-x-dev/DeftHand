package com.joker.defthand.feature.ai.impl.view

import androidx.activity.compose.BackHandler
import android.os.SystemClock
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
import com.joker.defthand.feature.ai.impl.viewmodel.AiViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.SnackbarHostState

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
    // 页面契约：把 ViewModel 收窄为页面实际读取的状态与动作。
    val contract = remember(viewModel) { AiChatScreenContractAdapter(viewModel) }
    // 输入胶囊契约：模型、输入草稿与运行统计。
    val composerContract = remember(viewModel) { AiComposerContractAdapter(viewModel) }
    AiScreen(
        contract = contract,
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
 * @param composerContract 输入胶囊契约
 * @param topInset 首页共用顶栏高度
 * @param imeEnabled 是否响应键盘高度
 * @author Joker.X
 */
@Composable
internal fun AiScreen(
    contract: AiChatScreenContract,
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
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 动画播放记录按会话重建：首次进入会话时播放，之后只有新消息播放。
    val animationTracker = remember(conversationId) { AiMessageAnimationTracker() }
    // 是否贴近底部：以「末项底部距离视口底部」的余量判定，轻微滑动不会立刻弹出回到底部入口。
    var atBottom by remember { mutableStateOf(true) }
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
    // 进入会话立即定位到最底部，避免首屏先显示旧消息再跳。
    LaunchedEffect(conversationId, entries.isNotEmpty()) {
        if (entries.isNotEmpty()) listState.scrollToBottom(animate = false)
    }
    // 发送新消息后无条件滚到底部：用户刚发出问题，必须看到自己的话。
    val lastUserMessageIndex = remember(entries) {
        entries.indexOfLast { entry -> entry is AiChatEntry.User }
    }
    LaunchedEffect(lastUserMessageIndex) {
        if (lastUserMessageIndex >= 0 && entries.isNotEmpty()) {
            listState.scrollToBottom(animate = true)
        }
    }
    // 执行过程中新增消息只在本来就贴底时跟随，避免打断向上翻阅。
    LaunchedEffect(entries.size, runPhase) {
        if (entries.isNotEmpty() && atBottom) {
            listState.scrollToBottom(animate = true)
        }
    }
    // 推荐条在运行结束后异步出现，贴底时把它带入视野，避免新增入口停在屏幕下方。
    LaunchedEffect(replySuggestions.hasContent) {
        if (!replySuggestions.hasContent || entries.isEmpty() || !atBottom) return@LaunchedEffect
        // 等待尾部条目完成一次布局测量后再滚动到最后一项。
        withFrameNanos { }
        listState.scrollToBottom(animate = true)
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
 * 这里在末项进入视口后补齐它超出视口的高度与底部内边距，确保最终落在内容末尾。
 *
 * @param animate 是否使用平滑滚动
 * @author Joker.X
 */
private suspend fun LazyListState.scrollToBottom(animate: Boolean) {
    val lastIndex = layoutInfo.totalItemsCount - 1
    if (lastIndex < 0) return
    if (animate) animateScrollToItem(lastIndex) else scrollToItem(lastIndex)
    // 消息展开或流式输出会在滚动期间继续撑高，单次滚动无法到底：在短时间内持续追赶末尾。
    val deadline = SystemClock.uptimeMillis() + BOTTOM_FOLLOW_MILLIS
    while (canScrollForward && SystemClock.uptimeMillis() < deadline) {
        val info = layoutInfo
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        val lastItem = info.visibleItemsInfo.firstOrNull { item -> item.index == info.totalItemsCount - 1 }
        if (lastItem == null) {
            scrollToItem((info.totalItemsCount - 1).coerceAtLeast(0))
            continue
        }
        val overflow = (lastItem.size + info.afterContentPadding - viewport).coerceAtLeast(0)
        if (overflow > 0) scrollBy(overflow.toFloat()) else scrollBy(info.viewportEndOffset.toFloat())
        withFrameNanos { }
    }
}

/** 底部判定防抖时长（毫秒）。 */
private const val BOTTOM_SETTLE_MILLIS = 500L

/** 距底部仍视为贴底的余量。 */
private val BOTTOM_SLOP = 24.dp

/** 回到底部时继续追赶内容增长的时长（毫秒）。 */
private const val BOTTOM_FOLLOW_MILLIS = 600L

/** 朗读播放条或消息进入动画时长（毫秒）。 */
internal const val ANIM_MILLIS = 300