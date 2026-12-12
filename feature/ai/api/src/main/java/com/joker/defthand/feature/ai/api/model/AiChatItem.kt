package com.joker.defthand.feature.ai.api.model

/**
 * 对话列表项。
 *
 * 一轮任务内的思考与执行步骤合并为 [Process] 一组，避免每步各占一行把对话流撑满；
 * 其余消息一条一项。聚合放在领域层，便于单测覆盖。
 *
 * @author Joker.X
 */
sealed interface AiChatItem {

    /** 列表项的稳定键，用于 LazyColumn 复用。 */
    val key: String

    /**
     * 单条消息。
     *
     * @param message 消息
     * @author Joker.X
     */
    data class Single(
        val message: AiMessage,
        /** 是否为当前会话最近一条计划；只有它能展示「开始执行 / 取消任务」。 */
        val latestPlan: Boolean = false,
    ) : AiChatItem {
        override val key: String get() = message.id
    }

    /**
     * 一轮任务的过程：思考与执行步骤按时间顺序排列。
     *
     * @param messages 过程消息，至少包含一条
     * @param latestRun 是否为当前会话最近一轮；只有最近一轮才展示实时执行状态
     * @author Joker.X
     */
    data class Process(
        val messages: List<AiMessage>,
        val latestRun: Boolean = false,
    ) : AiChatItem {
        override val key: String get() = "process-" + messages.first().id
    }
}

/** 参与过程聚合的消息种类：思考与执行步骤都属于「过程」。 */
private fun AiChatKind.isProcess(): Boolean =
    this == AiChatKind.THINKING || this == AiChatKind.STEP

/**
 * 把会话消息按种类聚合为列表项。
 *
 * 以用户输入为界划分「一轮」：同一轮内的思考与步骤不论落库先后，都归入同一组，
 * 组的显示位置锚定在该轮首条过程消息处，后续追加只增长组内条目。
 * 这样即便步骤与结论的写入顺序抖动，一轮任务也只会出现一行过程摘要。
 *
 * @param messages 会话消息，按会话内序号升序
 * @return 列表项
 * @author Joker.X
 */
fun buildChatItems(messages: List<AiMessage>): List<AiChatItem> {
    // 每项带上锚点序号，最后统一排序，保证组的位置不随追加消息而跳动。
    val entries = mutableListOf<Pair<Int, AiChatItem>>()
    val process = mutableListOf<AiMessage>()
    var processAnchor = -1

    fun flushProcess() {
        if (process.isNotEmpty()) {
            entries.add(
                processAnchor to AiChatItem.Process(
                    messages = process.sortedBy { it.seq }.toList(),
                    // 最后收口的一组即最近一轮，只有它需要跟随实时运行态刷新。
                    latestRun = false,
                ),
            )
            process.clear()
            processAnchor = -1
        }
    }

    messages.forEach { message ->
        when {
            message.kind.isProcess() -> {
                if (processAnchor < 0) processAnchor = message.seq
                process.add(message)
            }

            // 用户输入标志新一轮开始，先把上一轮的过程收口。
            message.kind == AiChatKind.USER_TEXT -> {
                flushProcess()
                entries.add(message.seq to AiChatItem.Single(message))
            }

            else -> entries.add(message.seq to AiChatItem.Single(message))
        }
    }
    flushProcess()
    val sorted = entries.sortedBy { it.first }.map { it.second }
    // 最近一轮的过程组才展示「执行中」，历史轮次固定为完成态，避免切轮时历史全部变成执行中。
    val lastProcessIndex = sorted.indexOfLast { it is AiChatItem.Process }
    val lastPlanIndex = sorted.indexOfLast { it is AiChatItem.Single && it.message.kind == AiChatKind.PLAN }
    return sorted.mapIndexed { index, item ->
        when {
            index == lastProcessIndex && item is AiChatItem.Process -> item.copy(latestRun = true)
            index == lastPlanIndex && item is AiChatItem.Single -> item.copy(latestPlan = true)
            else -> item
        }
    }
}
