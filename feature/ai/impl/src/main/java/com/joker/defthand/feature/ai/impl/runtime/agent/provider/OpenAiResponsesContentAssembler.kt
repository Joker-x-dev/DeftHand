package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import kotlinx.serialization.json.JsonObject

/**
 * OpenAI Responses 可见输出块装配。
 *
 * 同一内容族的连续增量延续同一输出块，族切换时先结束当前块；完成事件按权威文本校正块内容，
 * 终态部件与输出条目结束时统一收口。块序号由本类统一分配，保证与工具调用的序号交错正确。
 *
 * @param onEvent 流式事件回调
 * @author Joker.X
 */
internal class OpenAiResponsesContentAssembler(
    private val onEvent: (ProviderEvent) -> Unit,
) {

    /** 已下发的可见输出块。 */
    private val contentBlocks = mutableListOf<StreamingContentBlock>()

    /** 当前正在追加的可见输出块。 */
    private var activeVisibleBlock: StreamingContentBlock? = null

    /** 下一个可见输出块序号。 */
    private var nextBlockIndex = 0

    /**
     * 分配下一个输出块序号。
     *
     * @return 输出块序号
     * @author Joker.X
     */
    fun allocateIndex(): Int = nextBlockIndex++

    /** 结束全部未结束的输出块。 */
    fun finishRemainingBlocks() {
        contentBlocks.filter { !it.ended }.forEach { finishContentBlock(it) }
    }

    /**
     * 结束输出块。
     *
     * @param block 输出块
     * @param content 结束时的完整文本
     * @param force 是否强制以给定文本整体替换已渲染内容
     * @author Joker.X
     */
    internal fun finishContentBlock(
        block: StreamingContentBlock,
        content: String = block.content.toString(),
        force: Boolean = false,
    ) {
        if (block.ended && !force) return
        onEvent(
            ProviderEvent.BlockEnd(
                kind = block.kind,
                index = block.contentIndex,
                blockId = block.identity.itemId.ifBlank { null },
                content = content,
                replaceContent = force && content != block.content.toString(),
            ),
        )
        block.ended = true
        if (activeVisibleBlock === block) activeVisibleBlock = null
    }

    /**
     * 结束当前可见输出块。
     *
     * @author Joker.X
     */
    internal fun finishActiveVisibleBlock() {
        activeVisibleBlock?.let { finishContentBlock(it) }
    }

    /**
     * 追加可见输出增量。
     *
     * 同一内容族的连续增量延续同一输出块，族切换时先结束当前块。
     *
     * @param event 流式事件
     * @param kind 输出块类型
     * @param family 内容族
     * @param delta 增量文本
     * @author Joker.X
     */
    internal fun appendContentDelta(
        event: JsonObject,
        kind: AgentEvent.AssistantBlockKind,
        family: String,
        delta: String,
    ) {
        if (delta.isEmpty()) return
        val identity = event.contentIdentity(family)
        val existing = activeVisibleBlock?.takeIf { it.kind == kind && it.identity.matches(identity) }
        val block = existing ?: run {
            finishActiveVisibleBlock()
            StreamingContentBlock(
                kind = kind,
                contentIndex = nextBlockIndex++,
                identity = identity,
            ).also { created ->
                contentBlocks += created
                activeVisibleBlock = created
                onEvent(
                    ProviderEvent.BlockStart(
                        kind = kind,
                        index = created.contentIndex,
                        blockId = identity.itemId.ifBlank { null },
                    ),
                )
            }
        }
        block.content.append(delta)
        onEvent(ProviderEvent.BlockDelta(kind, block.contentIndex, delta))
    }

    /**
     * 按完成事件校正并结束输出块。
     *
     * @param event 流式事件
     * @param family 内容族
     * @param authoritativeKey 权威文本字段名
     * @author Joker.X
     */
    internal fun finishContentEvent(event: JsonObject, family: String, authoritativeKey: String) {
        val identity = event.contentIdentity(family)
        val block = activeVisibleBlock?.takeIf { it.identity.matches(identity) }
            ?: contentBlocks.lastOrNull { !it.ended && it.identity.matches(identity) }
            ?: return
        val authoritative = event.stringValue(authoritativeKey).orEmpty()
        if (authoritative.isNotEmpty() && authoritative.startsWith(block.content.toString())) {
            val suffix = authoritative.substring(block.content.length)
            if (suffix.isNotEmpty()) {
                block.content.append(suffix)
                onEvent(ProviderEvent.BlockDelta(block.kind, block.contentIndex, suffix))
            }
        }
        finishContentBlock(block)
    }

    /**
     * 结束指定输出条目下未结束的输出块。
     *
     * @param itemId 输出条目标识
     * @param outputIndex 输出条目序号
     * @author Joker.X
     */
    internal fun finishOutputItem(itemId: String, outputIndex: Int) {
        contentBlocks
            .filter { block -> !block.ended && block.identity.matchesItem(itemId, outputIndex) }
            .forEach { finishContentBlock(it) }
    }

    /**
     * 以终态内容校正单个输出块。
     *
     * @param part 终态内容部件
     * @author Joker.X
     */
    internal fun reconcileFinalPart(part: FinalContentPart) {
        val matchingBlocks = contentBlocks.filter { block ->
            block.kind == part.kind && block.identity.matches(part.identity)
        }
        if (matchingBlocks.size == 1) {
            val block = matchingBlocks.single()
            if (block.ended && part.content == block.content.toString()) return
            if (!block.ended && part.rawContent.startsWith(block.content.toString())) {
                val suffix = part.rawContent.substring(block.content.length)
                if (suffix.isNotEmpty()) {
                    block.content.append(suffix)
                    onEvent(ProviderEvent.BlockDelta(block.kind, block.contentIndex, suffix))
                }
            }
            finishContentBlock(block, content = part.content, force = true)
            return
        }

        if (matchingBlocks.isNotEmpty()) {
            matchingBlocks.filter { !it.ended }.forEach { finishContentBlock(it) }
            return
        }

        finishActiveVisibleBlock()
        val block = StreamingContentBlock(
            kind = part.kind,
            contentIndex = nextBlockIndex++,
            identity = part.identity,
        ).also { contentBlocks += it }
        onEvent(
            ProviderEvent.BlockStart(
                kind = part.kind,
                index = block.contentIndex,
                blockId = part.identity.itemId.ifBlank { null },
            ),
        )
        if (part.content.isNotEmpty()) {
            block.content.append(part.content)
            onEvent(ProviderEvent.BlockDelta(part.kind, block.contentIndex, part.content))
        }
        finishContentBlock(block, content = part.content)
    }

    /**
     * 读取事件的内容标识。
     *
     * @param family 内容族
     * @return 内容标识
     * @author Joker.X
     */
    internal fun JsonObject.contentIdentity(family: String): ResponsesContentIdentity =
        ResponsesContentIdentity(
            family = family,
            itemId = stringValue("item_id").orEmpty(),
            outputIndex = intValue("output_index") ?: -1,
            partIndex = when (family) {
                REASONING_SUMMARY_FAMILY ->
                    intValue("summary_index") ?: intValue("content_index") ?: 0
                else -> intValue("content_index") ?: 0
            },
        )
}

/** 连续下发的可见输出块。 */
internal data class StreamingContentBlock(
    val kind: AgentEvent.AssistantBlockKind,
    val contentIndex: Int,
    val identity: ResponsesContentIdentity,
    val content: StringBuilder = StringBuilder(),
    var ended: Boolean = false,
) {
}

