package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.mutableStateMapOf

/**
 * 流式内容区域。
 *
 * 同一消息的正文与思考各自维护解析会话：两者内容不同、显现节奏不同，共用同一会话会使解析目标
 * 互相覆盖，思考文本因此可能进入正文文档。
 *
 * @author Joker.X
 */
internal enum class StreamingMarkdownRegion {

    /** 助手正文。 */
    Body,

    /** 思考过程。 */
    Thinking,
}

/**
 * 流式状态缓存。
 *
 * 流式状态按消息与区域组合键跨条目挂载保留；已结束且脱离组合的文档交给有界静态缓存。
 *
 * @author Joker.X
 */
internal class StreamingMarkdownStateCache {

    /** 按组合键保留的流式状态。 */
    private val retainedStates = mutableStateMapOf<String, StreamingMarkdownState>()

    /** 当前保留的全部状态，键为 [streamingMarkdownCacheKey] 生成的组合键。 */
    val states: Map<String, StreamingMarkdownState> get() = retainedStates

    /**
     * 读取或创建指定消息与区域的流式状态。
     *
     * @param messageId 消息标识
     * @param region 内容区域，默认正文
     * @return 流式状态
     * @author Joker.X
     */
    fun getOrCreate(
        messageId: String,
        region: StreamingMarkdownRegion = StreamingMarkdownRegion.Body,
    ): StreamingMarkdownState = retainedStates.getOrPut(streamingMarkdownCacheKey(messageId, region)) {
        StreamingMarkdownState()
    }

    /**
     * 读取指定消息与区域已保留的流式状态。
     *
     * @param messageId 消息标识
     * @param region 内容区域，默认正文
     * @return 流式状态，未保留时为 null
     * @author Joker.X
     */
    fun get(
        messageId: String,
        region: StreamingMarkdownRegion = StreamingMarkdownRegion.Body,
    ): StreamingMarkdownState? = retainedStates[streamingMarkdownCacheKey(messageId, region)]

    /**
     * 找出已结束且未挂载的状态键。
     *
     * @param retainedKeys 仍需保留的组合键集合
     * @return 可丢弃的组合键
     * @author Joker.X
     */
    fun unusedKeys(retainedKeys: Set<String>): List<String> =
        retainedStates.entries.mapNotNull { (key, state) ->
            key.takeIf { it !in retainedKeys && !state.isAttachedToContent }
        }

    /**
     * 丢弃已结束并脱离组合的状态，把终态文档交给静态缓存。
     *
     * @param retainedKeys 仍需保留的组合键集合
     * @author Joker.X
     */
    fun discardUnused(retainedKeys: Set<String>) {
        unusedKeys(retainedKeys).forEach { key ->
            retainedStates.remove(key)?.snapshot?.let(staticMarkdownDocumentCache::put)
        }
    }
}

/**
 * 生成流式状态组合键。
 *
 * @param messageId 消息标识
 * @param region 内容区域
 * @return 组合键
 * @author Joker.X
 */
internal fun streamingMarkdownCacheKey(
    messageId: String,
    region: StreamingMarkdownRegion,
): String = when (region) {
    StreamingMarkdownRegion.Body -> messageId
    StreamingMarkdownRegion.Thinking -> messageId + "-thinking"
}
