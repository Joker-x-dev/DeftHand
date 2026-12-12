package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withContext

/**
 * 流式 Markdown 的解析与显现会话。
 *
 * 列表按消息身份保留会话，条目重新挂载时接用已有解析结果和显现进度。
 *
 * @author Joker.X
 */
internal class StreamingMarkdownState {

    /** 当前绑定到正文的组合数量。 */
    private var attachedContentCount by mutableIntStateOf(0)

    /** 是否仍有正文组合绑定。 */
    val isAttachedToContent: Boolean get() = attachedContentCount > 0

    /** 已交给静态视图呈现的完整内容，为空表示仍需流式呈现。 */
    var revealedContent by mutableStateOf<String?>(null)

    /** 解析会话。 */
    private val parserSession = StreamingGfmParserSession()

    /** 逐字显现协调器。 */
    val revealCoordinator = SmoothTextRevealCoordinator().apply { pauseAnimationsAndCatchUp() }

    /** 恢复动画状态。 */
    val restoreState = StreamingMarkdownRestoreState()

    /** 解析目标通道，只保留最新目标。 */
    val parseTargets = Channel<StreamingMarkdownTarget>(Channel.CONFLATED)

    /** 最近一次解析快照。 */
    var snapshot by mutableStateOf<StreamingGfmSnapshot?>(null)

    /**
     * 绑定一次正文组合。
     *
     * @author Joker.X
     */
    fun attachContent() {
        attachedContentCount += 1
    }

    /**
     * 解绑一次正文组合。
     *
     * @author Joker.X
     */
    fun detachContent() {
        check(attachedContentCount > 0)
        attachedContentCount -= 1
    }

    /**
     * 持续消费解析目标并在后台解析。
     *
     * @author Joker.X
     */
    suspend fun parseUpdates() = consumeStreamingMarkdownTargets(
        targets = parseTargets,
        parse = { target ->
            withContext(Dispatchers.Default) {
                parserSession.parse(target.content, isComplete = !target.isStreaming, style = target.style)
            }
        },
        publish = { snapshot = it },
    )
}

/**
 * 一次解析目标。
 *
 * @param content 内容
 * @param isStreaming 是否仍在流式输出
 * @param style 行内样式
 * @author Joker.X
 */
internal data class StreamingMarkdownTarget(
    val content: String,
    val isStreaming: Boolean,
    val style: MarkdownInlineStyle = MarkdownInlineStyle.Default,
)

/**
 * 消费解析目标并发布解析结果。
 *
 * @param targets 目标通道
 * @param parse 解析函数
 * @param publish 发布函数
 * @author Joker.X
 */
internal suspend fun consumeStreamingMarkdownTargets(
    targets: ReceiveChannel<StreamingMarkdownTarget>,
    parse: suspend (StreamingMarkdownTarget) -> StreamingGfmSnapshot,
    publish: (StreamingGfmSnapshot) -> Unit,
) {
    var target = targets.receiveCatching().getOrNull() ?: return
    while (true) {
        while (true) {
            target = targets.tryReceive().getOrNull() ?: break
        }
        val parsed = parse(target)
        val newerTarget = targets.tryReceive().getOrNull()
        // 追加分片不会使已解析的前缀失效。若每次有新目标就丢弃结果，持续高速流会饿死显示端；
        // 只有上游纠正全文或重新打开终态时，才跳过不再适用的快照。
        if (newerTarget == null ||
            (newerTarget.content.startsWith(parsed.originalSource) &&
                (!parsed.isComplete || newerTarget == target))
        ) {
            publish(parsed)
        }
        target = newerTarget ?: targets.receiveCatching().getOrNull() ?: return
    }
}
