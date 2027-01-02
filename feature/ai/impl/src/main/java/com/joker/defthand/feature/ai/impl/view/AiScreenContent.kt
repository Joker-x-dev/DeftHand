package com.joker.defthand.feature.ai.impl.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.tts.AiTtsState
import com.joker.defthand.core.ui.component.scaffold.BottomBarGlow
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.component.AI_CHAT_HAZE_EXTRA_HEIGHT
import com.joker.defthand.feature.ai.impl.component.AiAuroraBackground
import com.joker.defthand.feature.ai.impl.component.AiChatListActions
import com.joker.defthand.feature.ai.impl.component.AiChatListCompaction
import com.joker.defthand.feature.ai.impl.component.AiChatListInsets
import com.joker.defthand.feature.ai.impl.component.AiChatListScroll
import com.joker.defthand.feature.ai.impl.component.AiChatListTts
import com.joker.defthand.feature.ai.impl.component.AiChatMessageList
import com.joker.defthand.feature.ai.impl.component.AiChatSkeleton
import com.joker.defthand.feature.ai.impl.component.AiComposer
import com.joker.defthand.feature.ai.impl.component.AiEmptyChatContent
import com.joker.defthand.feature.ai.impl.component.AiMessageAnimationTracker
import com.joker.defthand.feature.ai.impl.component.AiRunControls
import com.joker.defthand.feature.ai.impl.component.AiTtsControlBar
import com.joker.defthand.feature.ai.impl.contract.AiChatScreenContract
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.state.AiUiState
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop

/**
 * AI 对话页视口尺寸。
 *
 * @param topInset 首页共用顶栏占用的高度
 * @param contentTopPadding Scaffold 顶部安全区内边距
 * @param imeTargetVisible 键盘目标是否可见：动画开始时即切换，用于输入框折叠时序
 * @param composerReserve 悬浮输入框占用的高度
 * @param imeEnabled 是否响应键盘高度
 * @author Joker.X
 */
internal data class AiChatViewport(
    val topInset: Dp,
    val contentTopPadding: Dp,
    val imeTargetVisible: Boolean,
    val composerReserve: Dp,
    val imeEnabled: Boolean,
)

/**
 * 消息列表滚动状态。
 *
 * @param listState 消息列表滚动状态
 * @param atBottom 是否贴近底部
 * @param animationTracker 消息动画记录
 * @author Joker.X
 */
internal data class AiChatScroll(
    val listState: LazyListState,
    val atBottom: Boolean,
    val animationTracker: AiMessageAnimationTracker,
)

/**
 * 朗读渲染状态。
 *
 * @param available 朗读是否可用
 * @param activeId 正在朗读的消息标识
 * @param state 朗读播放状态
 * @param spokenText 当前朗读句子
 * @author Joker.X
 */
internal data class AiTtsPlayback(
    val available: Boolean,
    val activeId: String?,
    val state: AiTtsState,
    val spokenText: String?,
)

/**
 * 输入区组合槽。
 *
 * 页面默认组合真实输入组件；预览可注入使用同一无状态输入内容与静态契约的宿主，
 * 避免为渲染预览创建 Hilt ViewModel，同时保留相同的输入区尺寸上报与布局位置。
 */
internal typealias AiComposerSlot = @Composable (
    imeTargetVisible: Boolean,
    runControls: AiRunControls,
    onSend: (List<AiComposerAttachment>) -> Boolean,
) -> Unit

/**
 * AI 模式页面内容：极光背景、消息区或欢迎态、悬浮输入框与朗读播放条。
 *
 * 只接收契约、可渲染数据与事件回调，不读取 ViewModel；页面级状态与滚动跟随由 [AiScreen] 负责。
 * 内容区单独录制为输入区凝光的取样源，输入区绘制在录制层之外，采样内容区的渐进模糊。
 *
 * @param contract 页面契约
 * @param composerContract 输入胶囊契约
 * @param viewport 视口尺寸
 * @param entries 与滚动状态对应的消息快照
 * @param scroll 消息列表滚动状态
 * @param tts 朗读渲染状态
 * @param onSend 提交任务回调
 * @param onComposerHeightChange 输入框高度变化回调
 * @param onJumpToBottom 回到底部回调
 * @param onLocateTtsMessage 定位正在朗读的消息回调
 * @param composerSlot 可替换的输入区组合槽，为空时使用真实输入组件
 * @author Joker.X
 */
@Composable
internal fun AiScreenContent(
    entries: List<AiChatEntry>,
    contract: AiChatScreenContract,
    composerContract: AiComposerContract,
    viewport: AiChatViewport,
    scroll: AiChatScroll,
    tts: AiTtsPlayback,
    onSend: (List<AiComposerAttachment>) -> Boolean,
    onComposerHeightChange: (Int) -> Unit,
    onJumpToBottom: () -> Unit,
    onLocateTtsMessage: () -> Unit,
    composerSlot: AiComposerSlot? = null,
) {
    // 页面阶段。
    val uiState by contract.uiState.collectAsStateWithLifecycle()
    // 当前运行阶段。
    val runPhase by contract.runPhase.collectAsStateWithLifecycle()
    // 待审批工具请求。
    val pendingApprovals by contract.pendingApprovals.collectAsStateWithLifecycle()
    // 当前会话标识：切换会话时隔离附件与输入任务。
    val conversationId by contract.currentConversationId.collectAsStateWithLifecycle()
    // 键盘高度由外层 Box 的 imePadding 在布局阶段处理，组合期只使用安全区高度。
    val bottomInset = bottomSafeArea()
    // 最后一次运行的推荐回复。
    val replySuggestions by contract.replySuggestions.collectAsStateWithLifecycle()
    // 压缩进行中标记：覆盖层过滤与任务控制据此隐藏。
    val isCompact by contract.isCompactingNow.collectAsStateWithLifecycle()
    // 压缩结果提示文案。
    val compactResultText by contract.compactResultText.collectAsStateWithLifecycle()
    // 当前运行是否为压缩操作。
    val compactRun by contract.isCompactRun.collectAsStateWithLifecycle()
    // 运行控制入口：暂停、继续与停止由思考状态行与输入框提交，消息流不再渲染常驻按钮；
    // 上下文压缩属于维护动作，不提供任务控制，因此压缩期间不上报活动阶段。
    val runControls = remember(runPhase, isCompact, contract) {
        AiRunControls(
            phase = if (isCompact) AgentRunPhase.IDLE else runPhase,
            onPause = contract::onPause,
            onResume = contract::onResume,
            onStop = contract::onCancel,
        )
    }

    // 列表参数在重组之间保持引用稳定：TTS 状态与输入框高度变化不再让整个消息列表重组。
    val listActions = remember(contract, composerContract) {
        AiChatListActions(
            onRewind = contract::onRewindTo,
            onRegenerate = contract::onRegenerateMessage,
            onDelete = contract::onDeleteMessage,
            onBranch = contract::onBranchMessage,
            onResolveImage = contract::resolveImage,
            onPreviewImage = contract::onPreviewImage,
            onConvertTrace = contract::onConvertTrace,
            traceOffer = contract::traceOffer,
            onPrefillSuggestion = composerContract::onTaskChange,
            onApprove = contract::onApprove,
            onReject = contract::onReject,
            onSaveGeneratedImages = contract::onSaveGeneratedImages,
            onShareGeneratedImage = contract::onShareGeneratedImage,
            onEditGeneratedImage = contract::onEditGeneratedImage,
            onStopSubagent = contract::onStopSubagent,
            loadSubagentSnapshot = contract::loadSubagentSnapshot,
        )
    }
    val listTts = remember(tts.available, tts.activeId, tts.spokenText, contract.ttsController) {
        AiChatListTts(
            enabled = tts.available,
            activeId = tts.activeId,
            spokenText = tts.spokenText,
            controller = contract.ttsController,
        )
    }
    val listInsets = remember(
        viewport.contentTopPadding,
        viewport.topInset,
        viewport.composerReserve,
        bottomInset,
    ) {
        AiChatListInsets(
            top = viewport.contentTopPadding + viewport.topInset + SpaceVerticalMedium,
            bottom = viewport.composerReserve +
                SpaceVerticalMedium +
                bottomInset +
                AI_CHAT_HAZE_EXTRA_HEIGHT +
                SpaceVerticalSmall,
            jumpButtonBottom = viewport.composerReserve +
                SpaceVerticalMedium +
                bottomInset +
                SpaceVerticalLarge,
        )
    }

    // 内容区从屏幕顶端开始绘制：消息列表以内容内边距让开顶栏，滚动时才能经过顶栏下方，
    // 让顶栏凝光采样到真实内容；顶部固定内容自行叠加顶栏高度。底部安全区由本页 Scaffold 提供。
    val imeInsets = WindowInsets.ime
    Box(modifier = Modifier.fillMaxSize()) {
        // 输入区凝光的取样源：只录制极光背景与消息区，输入区作为兄弟节点绘制在录制层之外，
        // 因此采样到的是内容区而不是输入区自身。运行时 Shader 不可用时为空，凝光退回不透明底色。
        val contentBaseColor = AppColors.surface
        val backdrop: LayerBackdrop? = if (isRuntimeShaderSupported()) {
            // 内容区存在透明像素，捕获层内铺设与页面一致的不透明底色，屏幕与捕获共用一次录制。
            rememberLayerBackdrop(backgroundColor = contentBaseColor)
        } else {
            null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            // 底部极光渐变背景。
            AiAuroraBackground(modifier = Modifier.align(Alignment.BottomCenter))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // 键盘弹出时压缩列表视口：布局阶段读取 inset，避免每帧重组消息列表。
                    .then(if (viewport.imeEnabled) Modifier.imePadding() else Modifier),
            ) {
                if (uiState is AiUiState.Loading && entries.isEmpty()) {
                    // 读取历史时先铺聊天骨架，布局节律与真实消息一致。
                    AiChatSkeleton(
                        modifier = Modifier
                            .weight(1f)
                            .padding(
                                top = viewport.contentTopPadding + viewport.topInset + SpaceVerticalMedium,
                            ),
                    )
                } else if (entries.isEmpty()) {
                    // 空会话沿用品牌引导与推荐任务，输入框固定在底部。
                    AiEmptyChatContent(
                        modifier = Modifier
                            .weight(1f)
                            // 推荐项可滚入渐进模糊区，底部仅避让输入框与未被键盘覆盖的安全区。
                            .imeSafeAreaGap(imeInsets, bottomInset, viewport.imeEnabled)
                            .padding(bottom = viewport.composerReserve + SpaceVerticalMedium)
                            .padding(top = viewport.contentTopPadding + viewport.topInset),
                        onPick = composerContract::onTaskChange,
                    )
                } else {
                    AiChatMessageList(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        entries = entries,
                        runPhase = runPhase,
                        pendingApprovals = pendingApprovals,
                        tts = listTts,
                        scroll = AiChatListScroll(
                            listState = scroll.listState,
                            atBottom = scroll.atBottom,
                            animationTracker = scroll.animationTracker,
                            onJumpToBottom = onJumpToBottom,
                        ),
                        insets = listInsets,
                        actions = listActions,
                        suggestions = replySuggestions,
                        compaction = AiChatListCompaction(
                            running = isCompact,
                            text = compactResultText,
                            compactRun = compactRun,
                        ),
                    )
                }
            }
        }
        // 输入区：玻璃层铺到屏幕底（键盘收起时把手势条一并罩住），只有模糊与淡着色；
        // 输入框在玻璃内部让开安全区，键盘抬起时整块同步上移。
        // 输入区与安全区之间的间隙在布局阶段读取键盘高度，键盘收起结束时不会跳变。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // 键盘高度交给布局阶段消费，输入区随键盘平滑上移。
                .then(if (viewport.imeEnabled) Modifier.imePadding() else Modifier),
        ) {
            BottomBarGlow(
                    // 取样源为内容区录制层，输入区本身不参与录制。
                    backdrop = backdrop,
                    enabled = LocalAppSettings.current.enableBlur,
                    baseColor = AppColors.background,
                    extraHeight = AI_CHAT_HAZE_EXTRA_HEIGHT,
                    // 底栏仅采样渐进模糊，保留极光背景的原始色彩。
                    tintStrength = 0f,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = SpaceVerticalMedium)
                            .imeSafeAreaGap(
                                imeInsets = imeInsets,
                                safeArea = bottomSafeArea(),
                                imeEnabled = viewport.imeEnabled,
                            ),
                    ) {
                        Box(
                            modifier = Modifier.onSizeChanged { onComposerHeightChange(it.height) },
                        ) {
                            if (composerSlot != null) {
                                composerSlot(
                                    viewport.imeTargetVisible,
                                    runControls,
                                    onSend,
                                )
                            } else {
                                AiComposer(
                                    contract = composerContract,
                                    conversationId = conversationId,
                                    imeTargetVisible = viewport.imeTargetVisible,
                                    onSend = onSend,
                                    runControls = runControls,
                                    onDebugClick = { AiNavigator.toDebug() },
                                )
                            }
                        }
                    }
            }
        }
        // 朗读播放条悬浮在列表上方，不参与布局流动。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = viewport.contentTopPadding + viewport.topInset + SpaceVerticalSmall),
        ) {
            AnimatedVisibility(
                visible = tts.activeId != null,
                enter = slideInVertically(tween(ANIM_MILLIS)) { -it } + fadeIn(tween(ANIM_MILLIS)),
                exit = slideOutVertically(tween(ANIM_MILLIS)) { -it } + fadeOut(tween(ANIM_MILLIS)),
            ) {
                contract.ttsController?.let { controller ->
                    AiTtsControlBar(
                        state = tts.state,
                        onPlayPause = {
                            if (tts.state == AiTtsState.PLAYING) controller.pause() else controller.resume()
                        },
                        onPrevious = controller::previousSentence,
                        onNext = controller::nextSentence,
                        onLocate = onLocateTtsMessage,
                        onClose = controller::stop,
                    )
                }
            }
        }
    }
}

/**
 * 输入区与系统安全区之间的动态间隙。
 *
 * 键盘高度在布局阶段读取：间隙取「安全区高度减键盘高度」的剩余量，
 * 键盘弹起时被完全覆盖，收起动画结束的最后一帧也不会出现跳变。
 *
 * @param imeInsets 键盘 inset，组合期捕获、布局期读取
 * @param safeArea 系统底部安全区高度
 * @param imeEnabled 是否响应键盘高度
 * @author Joker.X
 */
private fun Modifier.imeSafeAreaGap(
    imeInsets: WindowInsets,
    safeArea: Dp,
    imeEnabled: Boolean,
): Modifier {
    if (!imeEnabled) return padding(bottom = safeArea)
    return layout { measurable, constraints ->
        val gapPx = (safeArea.roundToPx() - imeInsets.getBottom(this)).coerceIn(0, constraints.maxHeight)
        // weight 分配固定高度时上下界相等，扣除安全区必须同步缩减最小高度和最大高度。
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight - gapPx).coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight - gapPx else constraints.maxHeight,
            ),
        )
        layout(placeable.width, placeable.height + gapPx) {
            placeable.placeRelative(0, 0)
        }
    }
}