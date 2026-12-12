package com.joker.defthand.feature.ai.impl.runtime.agent.provider
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini Interactions 协议常量。
 *
 * 集中声明步骤类型、事件类型、增量类型、终态状态与容量上限；解析、步骤累积与结果装配
 * 共用同一份定义，避免字符串与上限值在多处重复。
 *
 * @author Joker.X
 */
internal object GeminiStreamProtocol {

        /** SSE 结束标记。 */
        const val SSE_DONE = "[DONE]"

        /** 正文步骤类型。 */
        const val STEP_MODEL_OUTPUT = "model_output"

        /** 思考步骤类型。 */
        const val STEP_THOUGHT = "thought"

        /** 函数调用步骤类型。 */
        const val STEP_FUNCTION_CALL = "function_call"

        /** 托管搜索调用步骤类型。 */
        const val STEP_SEARCH_CALL = "google_search_call"

        /** 托管搜索结果步骤类型。 */
        const val STEP_SEARCH_RESULT = "google_search_result"

        /** 支持的步骤类型。 */
        val SUPPORTED_STEP_TYPES = setOf(
            STEP_MODEL_OUTPUT,
            STEP_THOUGHT,
            STEP_FUNCTION_CALL,
            STEP_SEARCH_CALL,
            STEP_SEARCH_RESULT,
        )

        /** 事件类型：步骤开始。 */
        const val EVENT_STEP_START = "step.start"

        /** 事件类型：步骤增量。 */
        const val EVENT_STEP_DELTA = "step.delta"

        /** 事件类型：步骤结束。 */
        const val EVENT_STEP_STOP = "step.stop"

        /** 事件类型：交互创建。 */
        const val EVENT_INTERACTION_CREATED = "interaction.created"

        /** 事件类型：交互状态更新。 */
        const val EVENT_INTERACTION_STATUS = "interaction.status_update"

        /** 事件类型：交互完成。 */
        const val EVENT_INTERACTION_COMPLETED = "interaction.completed"

        /** 事件类型：错误。 */
        const val EVENT_ERROR = "error"

        /** 增量类型：正文。 */
        const val DELTA_TEXT = "text"

        /** 增量类型：正文引用标注。 */
        const val DELTA_TEXT_ANNOTATION = "text_annotation_delta"

        /** 增量类型：思考摘要。 */
        const val DELTA_THOUGHT_SUMMARY = "thought_summary"

        /** 增量类型：思考签名。 */
        const val DELTA_SIGNATURE = "thought_signature"

        /** 增量类型：函数参数。 */
        const val DELTA_ARGUMENTS = "arguments_delta"

        /** 终态状态：要求执行工具。 */
        const val STATUS_REQUIRES_ACTION = "requires_action"

        /** 视为失败的终态状态。 */
        val FAILED_STATUSES = setOf("failed", "cancelled")

        /** 未完整生成的终态状态。 */
        val INCOMPLETE_STATUSES = setOf("incomplete", "budget_exceeded")

        /** 可接受的终态状态。 */
        val FINISHED_STATUSES = setOf(
            "completed",
            STATUS_REQUIRES_ACTION,
            "incomplete",
            "budget_exceeded",
        )

        /** 托管联网工具展示名。 */
        const val HOSTED_WEB_SEARCH_NAME = "网页搜索"

        /** 单个事件的字符上限。 */
        const val MAX_EVENT_CHARS = 2 * 1024 * 1024

        /** 单个响应的字符上限。 */
        const val MAX_STREAM_CHARS = 16 * 1024 * 1024

        /** 单个工具参数的字符上限。 */
        const val MAX_ARGUMENT_CHARS = 1024 * 1024

        /** 步骤数量上限。 */
        const val MAX_STEPS = 2048

        /** 单条搜索建议的字节上限。 */
        const val MAX_SUGGESTION_BYTES = 64 * 1024

        /** 单轮搜索建议的字节上限。 */
        const val MAX_ROUND_SUGGESTION_BYTES = 128 * 1024

        /** 单轮搜索建议条数上限。 */
        const val MAX_SUGGESTION_FRAGMENTS = 5
}
