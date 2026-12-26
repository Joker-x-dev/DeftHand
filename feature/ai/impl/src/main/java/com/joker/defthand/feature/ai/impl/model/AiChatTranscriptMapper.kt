package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentThinkingBlock
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 运行快照与消息表之间的双向转换。
 *
 * 写入方向把一次运行的消息序列转换为消息表行：用户输入、助手正文与工具活动各占一行，
 * 顺序号从本次运行的起始值连续分配；终止失败时补一条系统提示行，供历史回看展示错误。
 * 读取方向把历史行按轮次重新聚合成界面消息模型：一次用户输入及其后的助手正文、思考与工具
 * 活动合成一个助手气泡，工具汇总与运行统计按出现过的数据重建。
 *
 * 行标识由会话标识与顺序号拼成，同一次运行的重复落库因此是覆盖而非插入。
 *
 * @author Joker.X
 */
internal object AiChatTranscriptMapper {

    /** 运行失败提示码。 */
    const val NOTICE_RUN_FAILED = "run_failed"

    /** 工具执行成功状态。 */
    private const val TOOL_SUCCEEDED = "succeeded"

    /** 工具执行失败状态。 */
    private const val TOOL_FAILED = "failed"

    /**
     * 把运行快照转换为消息行。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 本次运行的起始顺序号
     * @param snapshot 运行快照
     * @param userImages 本轮用户消息携带的图片 data URL
     * @return 按顺序号递增的消息行
     * @author Joker.X
     */
    fun toRows(
        conversationId: String,
        fromSortIndex: Int,
        snapshot: AgentRunSnapshot,
        userImages: List<String> = emptyList(),
    ): List<AiMessageEntity> {
        val now = System.currentTimeMillis()
        val rows = mutableListOf<AiMessageEntity>()
        var sortIndex = fromSortIndex
        val imagesJson = AiChatImageJson.encode(userImages)
        snapshot.messages.forEachIndexed { index, message ->
            // 思考按块单独成行，保留每块耗时与先后顺序；正文行只承担回复内容。
            if (message is AgentRunMessage.Assistant) {
                message.thinkingBlocks
                    .filter { block -> block.text.isNotBlank() }
                    .forEach { block ->
                        rows.add(block.toRow(conversationId, sortIndex, now))
                        sortIndex++
                    }
            }
            // 图片只属于本轮的用户消息，避免写进后续补充指令或助手行。
            val messageImages = if (index == 0 && message is AgentRunMessage.User) imagesJson else null
            rows.add(message.toRow(conversationId, sortIndex, now, messageImages))
            sortIndex++
        }
        val error = snapshot.error
        if (snapshot.phase == AgentRunPhase.FAILED && error != null && error.message.isNotBlank()) {
            rows.add(
                AiMessageEntity(
                    id = rowId(conversationId, sortIndex),
                    conversationId = conversationId,
                    sortIndex = sortIndex,
                    type = AiMessageTypes.SYSTEM_NOTICE,
                    content = NOTICE_RUN_FAILED,
                    resultSummary = error.message,
                    status = AiMessageStatuses.DONE,
                    createdAt = now,
                ),
            )
        }
        return AiChatUsageMapper.apply(rows, snapshot.usage)
    }

    /**
     * 把历史行还原成界面消息模型。
     *
     * 以用户输入划分轮次；助手正文按出现顺序拼接，思考按独立思考行还原（旧数据回落为每轮一块），
     * 工具活动按发生顺序排列。
     * 历史消息一律按已结束渲染，不保留流式光标。
     *
     * @param conversationId 会话标识
     * @param rows 按顺序号升序的消息行
     * @return 界面消息列表
     * @author Joker.X
     */
    fun toEntries(conversationId: String, rows: List<AiMessageEntity>): List<AiChatEntry> {
        val entries = mutableListOf<AiChatEntry>()
        var turnIndex = 0
        var userText: String? = null
        var body = StringBuilder()
        var thinkingEntries = mutableListOf<AiThinkingEntry>()
        var legacyReasoning = mutableListOf<String>()
        var legacyReasoningOrders = mutableListOf<Int>()
        var tools = mutableListOf<AiToolActivity>()
        // 历史行按顺序号升序读取，记录出现次序即可把思考与工具还原到同一时间线。
        var traceOrder = 0
        var errorText: String? = null
        var failed = false
        var stats: AiRunStats? = null
        var userImages: List<String> = emptyList()

        fun flush() {
            val keyPrefix = "history-" + conversationId + "-" + turnIndex
            val currentUser = userText
            val hasAssistant = body.isNotBlank() ||
                thinkingEntries.isNotEmpty() ||
                legacyReasoning.isNotEmpty() ||
                tools.isNotEmpty() ||
                errorText != null
            if (currentUser != null) {
                entries.add(
                    AiChatEntry.User(
                        key = keyPrefix + "-user",
                        fromHistory = true,
                        text = currentUser,
                        turnIndex = turnIndex,
                        images = userImages,
                    ),
                )
            }
            if (hasAssistant) {
                val toolList = tools.toList()
                val entryList = if (thinkingEntries.isEmpty()) {
                    legacyReasoning.mapIndexed { index, text ->
                        AiThinkingEntry(
                            key = keyPrefix + "-thinking-" + index,
                            index = index,
                            text = text,
                            streaming = false,
                            order = legacyReasoningOrders.getOrNull(index) ?: index,
                        )
                    }
                } else {
                    thinkingEntries.mapIndexed { index, entry -> entry.copy(index = index) }
                }
                entries.add(
                    AiChatEntry.Assistant(
                        key = keyPrefix + "-assistant",
                        fromHistory = true,
                        body = AiAssistantBody(
                            text = body.toString(),
                            streaming = false,
                            failed = failed || errorText != null,
                        ),
                        thinking = entryList.takeIf { list -> list.isNotEmpty() }?.let { list ->
                            AiThinkingBlock(
                                key = keyPrefix + "-thinking",
                                streaming = false,
                                count = list.size,
                            )
                        },
                        thinkingEntries = entryList,
                        tools = toolList,
                        toolSummary = toolList
                            .takeIf { list -> list.isNotEmpty() }
                            ?.let { list ->
                                buildToolSummary(
                                    key = keyPrefix + "-tools",
                                    tools = list,
                                    stats = stats,
                                )
                            },
                        status = AiAssistantStatus(
                            phase = if (errorText != null) {
                                AiAssistantPhase.FAILED
                            } else {
                                AiAssistantPhase.COMPLETED
                            },
                            toolCount = toolList.size,
                            completedToolCount = toolList.count { tool -> !tool.isRunning },
                            runningToolCount = 0,
                        ),
                        stats = stats,
                        error = errorText,
                        turnIndex = turnIndex,
                    ),
                )
            }
            turnIndex++
            userText = null
            body = StringBuilder()
            thinkingEntries = mutableListOf()
            legacyReasoning = mutableListOf()
            legacyReasoningOrders = mutableListOf()
            tools = mutableListOf()
            errorText = null
            failed = false
            stats = null
            userImages = emptyList()
        }

        rows.forEach { row ->
            val rowStats = AiChatUsageMapper.toRunStats(row)
            when (row.type) {
                AiMessageTypes.USER -> {
                    // 新的用户输入开启新一轮，落库顺序即轮次顺序。
                    if (userText != null || body.isNotBlank() || thinkingEntries.isNotEmpty() ||
                        legacyReasoning.isNotEmpty() || tools.isNotEmpty()
                    ) {
                        flush()
                    }
                    userText = row.content
                    userImages = AiChatImageJson.decode(row.imagesJson)
                }

                AiMessageTypes.ASSISTANT -> {
                    appendSegment(body, row.content)
                    // 旧数据把思考写在助手行里；新数据有独立思考行，二者只取其一。
                    if (row.reasoningContent.isNotBlank()) {
                        legacyReasoning.add(row.reasoningContent)
                        legacyReasoningOrders.add(traceOrder++)
                    }
                    if (row.status == AiMessageStatuses.FAILED) failed = true
                    if (rowStats != null) stats = rowStats
                }

                AiMessageTypes.THINKING -> {
                    if (row.content.isNotBlank()) {
                        thinkingEntries.add(
                            AiThinkingEntry(
                                key = "history-" + conversationId + "-" + turnIndex + "-thinking-" + row.id,
                                index = thinkingEntries.size,
                                text = row.content,
                                // 历史消息一律按已结束渲染，避免中断的运行在重进会话后仍显示「思考中」。
                                streaming = false,
                                elapsedMs = row.elapsedSeconds?.let { seconds -> seconds * 1_000L },
                                order = traceOrder++,
                            ),
                        )
                    }
                }

                AiMessageTypes.TOOL -> {
                    tools.add(
                        AiToolActivity(
                            key = "history-" + conversationId + "-" + turnIndex + "-tool-" + row.id,
                            toolName = row.toolName.orEmpty(),
                            summary = row.resultSummary.orEmpty(),
                            state = when (row.toolStatus) {
                                TOOL_SUCCEEDED -> AiToolState.SUCCEEDED
                                TOOL_FAILED -> AiToolState.FAILED
                                else -> AiToolState.UNKNOWN
                            },
                            command = row.content.takeIf { text -> text.isNotBlank() },
                            argsPreview = row.argumentsSummary.orEmpty(),
                            imageCount = row.imageCount,
                            imagePath = row.imagePath,
                            rawResult = row.contentJson,
                            elapsedMs = row.elapsedSeconds?.let { seconds -> seconds * 1_000L } ?: 0L,
                            order = traceOrder++,
                        ),
                    )
                }

                AiMessageTypes.SYSTEM_NOTICE -> {
                    if (row.content == NOTICE_RUN_FAILED) {
                        errorText = row.resultSummary.orEmpty().ifBlank { null }
                        failed = true
                    } else {
                        appendSegment(body, row.resultSummary.orEmpty())
                    }
                }

                // 工具汇总行不单独渲染：气泡按工具行重新汇总。
                else -> Unit
            }
        }
        if (userText != null || body.isNotBlank() || thinkingEntries.isNotEmpty() ||
            legacyReasoning.isNotEmpty() || tools.isNotEmpty() || errorText != null
        ) {
            flush()
        }
        return entries
    }

    /**
     * 把单条运行消息转换为消息行。
     *
     * @param conversationId 会话标识
     * @param sortIndex 顺序号
     * @param now 写入时间戳
     * @return 消息行
     * @author Joker.X
     */
    /**
     * 把单条思考块转换为消息行。
     *
     * 耗时按秒落库，与消息表既有列一致；不足一秒的记录为 0 秒，界面据此显示「用时约 0 秒」。
     *
     * @param conversationId 会话标识
     * @param sortIndex 顺序号
     * @param now 写入时间戳
     * @return 思考消息行
     * @author Joker.X
     */
    private fun AgentThinkingBlock.toRow(
        conversationId: String,
        sortIndex: Int,
        now: Long,
    ): AiMessageEntity = AiMessageEntity(
        id = rowId(conversationId, sortIndex),
        conversationId = conversationId,
        sortIndex = sortIndex,
        type = AiMessageTypes.THINKING,
        content = text,
        status = if (streaming) AiMessageStatuses.STREAMING else AiMessageStatuses.DONE,
        elapsedSeconds = elapsedMs
            ?.let { ms -> (ms / 1_000L).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() },
        createdAt = now,
    )

    private fun AgentRunMessage.toRow(
        conversationId: String,
        sortIndex: Int,
        now: Long,
        imagesJson: String? = null,
    ): AiMessageEntity {
        val id = rowId(conversationId, sortIndex)
        return when (this) {
            is AgentRunMessage.User -> AiMessageEntity(
                id = id,
                conversationId = conversationId,
                sortIndex = sortIndex,
                type = AiMessageTypes.USER,
                content = text,
                imagesJson = imagesJson ?: AiChatImageJson.EMPTY,
                createdAt = now,
            )

            is AgentRunMessage.Assistant -> AiMessageEntity(
                id = id,
                conversationId = conversationId,
                sortIndex = sortIndex,
                type = AiMessageTypes.ASSISTANT,
                content = text,
                reasoningContent = thinking,
                status = if (streaming) AiMessageStatuses.STREAMING else AiMessageStatuses.DONE,
                createdAt = now,
                // 用量随本轮助手行落库，历史回看按轮还原，不会被后续轮次覆盖。
                contextTokens = usage?.contextTokens,
                inputTokens = usage?.inputTokens,
                outputTokens = usage?.outputTokens,
                reasoningTokens = usage?.reasoningTokens,
                cachedTokens = usage?.cachedTokens,
                cacheWriteTokens = usage?.cacheWriteTokens,
                llmMs = usage?.llmMs,
                toolMs = usage?.toolMs,
                ttftMs = usage?.ttftMs,
                ttftSteps = usage?.ttftSteps,
                decodeMs = usage?.decodeMs,
                decodeTokens = usage?.decodeTokens,
            )

            is AgentRunMessage.Tool -> AiMessageEntity(
                id = id,
                conversationId = conversationId,
                sortIndex = sortIndex,
                type = AiMessageTypes.TOOL,
                // 工具消息正文存放可展示命令，结果摘要单独成列。
                content = command.orEmpty(),
                status = AiMessageStatuses.DONE,
                toolCallId = toolCallId,
                toolName = toolName,
                toolStatus = when (success) {
                    true -> TOOL_SUCCEEDED
                    false -> TOOL_FAILED
                    null -> "unknown"
                },
                resultSummary = summary,
                imageCount = imageCount,
                imagePath = screenshotPath,
                // 敏感工具的原始参数与结果不落库，过程弹层只保留脱敏摘要。
                contentJson = if (sensitive) "" else resultContent,
                argumentsSummary = if (sensitive) null else sanitizeToolArguments(toolName, argumentsJson),
                elapsedSeconds = (elapsedMs / 1_000L).coerceAtLeast(0L).toInt(),
                createdAt = now,
            )
        }
    }

    /**
     * 按工具类型脱敏待持久化的参数摘要。
     *
     * @param toolName 工具名
     * @param argumentsJson 原始参数 JSON
     * @return 可写入会话记录的参数摘要
     * @author Joker.X
     */
    private fun sanitizeToolArguments(toolName: String, argumentsJson: String): String =
        if (toolName == com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog.TOOL_NAME) {
            com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenTranscriptSanitizer.sanitize(argumentsJson) ?: ""
        } else {
            argumentsJson
        }
}