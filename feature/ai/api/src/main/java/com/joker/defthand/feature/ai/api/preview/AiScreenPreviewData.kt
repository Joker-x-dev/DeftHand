package com.joker.defthand.feature.ai.api.preview

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiChatRole
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiMessage

/**
 * AI 会话页预览静态数据。
 *
 * 页面内容由会话消息驱动，预览需要消息、运行态、设置与已下载模型四类输入才能呈现完整布局；
 * 这些数据只在设计期使用，因此集中在此，不留在页面文件内部。
 *
 * @author Joker.X
 */
object AiScreenPreviewData {

    /** 预览用任务描述。 */
    const val TASK = "打开抖音帮我搜索原神"

    /** 预览用当前端侧模型展示名。 */
    const val LOCAL_MODEL_NAME = "Gemma 4 E2B"

    /** 预览用执行计划。 */
    val plan = listOf(
        "打开抖音应用",
        "点击搜索图标进入搜索页面",
        "在搜索框中输入“原神”",
        "点击搜索按钮进行搜索",
    )

    /** 预览用设置。 */
    val settings = AiSettingsUiState(
        useLocalModel = true,
        selectedLocalModelId = "Gemma-4-E2B-it",
    )

    /** 预览用已下载端侧模型，与端侧模型列表页共用同一份样本。 */
    val localModels = previewDownloadedModels

    /** 预览用会话标识，保证消息与运行态归属同一段会话。 */
    private const val CONVERSATION_ID = "preview-conversation"

    /**
     * 构造预览用消息。
     *
     * @param seq 会话内序号
     * @param kind 消息种类
     * @param content 正文
     * @param action 动作描述，非步骤消息为空
     * @param result 执行结果，非步骤消息为空
     * @param success 是否成功，非步骤消息为空
     * @param stepIndex 步骤序号，非步骤消息为空
     * @param durationMs 耗时
     * @return 消息
     * @author Joker.X
     */
    private fun message(
        seq: Int,
        kind: AiChatKind,
        content: String,
        action: String? = null,
        result: String? = null,
        success: Boolean? = null,
        stepIndex: Int? = null,
        durationMs: Long = 0L,
    ): AiMessage = AiMessage(
        id = "preview-$seq",
        conversationId = CONVERSATION_ID,
        seq = seq,
        role = if (kind == AiChatKind.USER_TEXT) AiChatRole.USER else AiChatRole.ASSISTANT,
        kind = kind,
        content = content,
        action = action,
        result = result,
        success = success,
        stepIndex = stepIndex,
        durationMs = durationMs,
    )

    /** 预览用用户输入。 */
    private val userMessage = message(1, AiChatKind.USER_TEXT, TASK)

    /** 预览用计划消息。 */
    private val planMessage = message(2, AiChatKind.PLAN, plan.joinToString("\n"))

    /** 预览用过程消息：思考与步骤交替，用于展示时间线与摘要行。 */
    private val processMessages = listOf(
        message(3, AiChatKind.THINKING, "先启动抖音，再在首页找到搜索入口。", durationMs = 600L),
        message(4, AiChatKind.STEP, "打开抖音应用", "打开抖音应用", "已启动", true, 1, 400L),
        message(5, AiChatKind.THINKING, "搜索入口在右上角，点击后进入搜索页。", durationMs = 500L),
        message(6, AiChatKind.STEP, "点击搜索图标", "点击搜索图标", "已进入搜索页", true, 2, 300L),
        message(7, AiChatKind.STEP, "输入“原神”", "输入“原神”", "已输入关键词", true, 3, 800L),
    )

    /** 预览用助手结论。 */
    private val answerMessage = message(
        8,
        AiChatKind.ASSISTANT_TEXT,
        "已在抖音搜索“原神”，结果页已经打开，需要我继续筛选视频或用户吗？",
        durationMs = 1200L,
    )

    /** 待确认计划的会话消息：展示计划卡片与开始执行按钮。 */
    val awaitingMessages = listOf(userMessage, planMessage)

    /** 待确认计划的运行态。 */
    val awaitingRun = AiRunSnapshot(
        conversationId = CONVERSATION_ID,
        task = TASK,
        plan = plan,
        awaitingStart = true,
    )

    /** 执行完成后的会话消息：展示过程摘要行与结论。 */
    val finishedMessages = listOf(userMessage, planMessage) + processMessages + answerMessage

    /** 执行完成后的运行态。 */
    val finishedRun = AiRunSnapshot(
        conversationId = CONVERSATION_ID,
        task = TASK,
        plan = plan,
        outcome = AiRunOutcome.SUCCESS,
        message = answerMessage.content,
    )

    /** 执行失败后的会话消息。 */
    val failedMessages = listOf(
        userMessage,
        planMessage,
        message(3, AiChatKind.STEP, "打开抖音应用", "打开抖音应用", "未找到应用", false, 1, 400L),
        message(4, AiChatKind.ERROR, "执行失败：未能打开抖音应用，请检查是否已安装。"),
    )

    /** 执行失败后的运行态。 */
    val failedRun = AiRunSnapshot(
        conversationId = CONVERSATION_ID,
        task = TASK,
        plan = plan,
        outcome = AiRunOutcome.FAILURE,
        message = "执行失败：未能打开抖音应用，请检查是否已安装。",
    )

    /** 纯聊天会话消息：没有计划与步骤，只有用户输入与助手回复。 */
    val chatMessages = listOf(
        message(1, AiChatKind.USER_TEXT, "帮我把这段话翻译成英文：明天见"),
        message(2, AiChatKind.ASSISTANT_TEXT, "See you tomorrow."),
    )

    /** 纯聊天会话的运行态。 */
    val chatRun = AiRunSnapshot(conversationId = CONVERSATION_ID, task = "", chatting = true)
}
