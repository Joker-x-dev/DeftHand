package com.joker.defthand.feature.ai.api.model.subagent

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 子智能体单个步骤快照。
 *
 * @param id 步骤标识，思考按轮次与序号生成，工具按工具调用标识生成
 * @param kind 步骤类型，取值见 [Companion.KIND_THINKING] 与 [Companion.KIND_TOOL]
 * @param title 展示标题，工具步骤取参数预览或工具名
 * @param detail 步骤详情，受快照预算裁剪
 * @param status 步骤状态
 * @param toolName 工具名，思考步骤为空
 */
@Serializable
data class SubagentStepSnapshot(
    val id: String = "",
    val kind: String = KIND_THINKING,
    val title: String = "",
    val detail: String = "",
    val status: String = STATUS_RUNNING,
    val toolName: String = "",
) {

    companion object {

        /** 思考步骤。 */
        const val KIND_THINKING = "thinking"

        /** 工具步骤。 */
        const val KIND_TOOL = "tool"

        /** 步骤进行中。 */
        const val STATUS_RUNNING = "running"

        /** 步骤成功。 */
        const val STATUS_SUCCESS = "success"

        /** 步骤失败。 */
        const val STATUS_FAILED = "failed"
    }
}

/**
 * 子智能体累计用量快照。
 *
 * @param inputTokens 输入 Token 合计
 * @param cachedTokens 命中缓存的输入 Token 合计
 * @param cacheWriteTokens 写入缓存的 Token 合计
 * @param outputTokens 输出 Token 合计
 * @param reasoningTokens 思考 Token 合计
 * @param llmMs 模型请求耗时合计
 */
@Serializable
data class SubagentUsageSnapshot(
    val inputTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reasoningTokens: Long = 0L,
    val llmMs: Long = 0L,
)

/**
 * 子智能体实时与终态活动快照。
 *
 * 快照随父运行进度事件发布，并写入父级 subagent 工具消息的命令字段用于回看；
 * 完整且未折叠的步骤与汇报另行持久化，详情面板按需从存储加载。
 *
 * @param subagentId 当前会话内唯一的子智能体标识
 * @param subagentType 展示模式标签
 * @param description 任务标题
 * @param prompt 最近一次派发指令
 * @param model 实际使用的模型展示名
 * @param resumed 是否为续接运行
 * @param readonly 是否处于只读沙箱
 * @param forked 是否继承父已完成历史
 * @param status 运行状态
 * @param stopReason 结束原因
 * @param currentAction 当前动作文案
 * @param steps 最近步骤列表
 * @param output 实时或最终汇报正文
 * @param error 失败或停止说明
 * @param usage 累计用量
 * @param totalToolSteps 累计工具调用次数
 * @param omittedSteps 因步骤上限或序列化预算折叠的早期步骤数
 * @param parentRunId 父运行标识，用于单实例停止
 * @param parentToolCallId 父工具调用标识，用于精确定位实例
 * @param sessionScopeKey 会话持久化作用域键
 */
@Serializable
data class SubagentActivitySnapshot(
    val subagentId: String = "",
    val subagentType: String = DEFAULT_MODE_LABEL,
    val description: String = "",
    val prompt: String = "",
    val model: String = "",
    val resumed: Boolean = false,
    val readonly: Boolean = false,
    val forked: Boolean = false,
    val status: String = STATUS_RUNNING,
    val stopReason: String = "",
    val currentAction: String = "",
    val steps: List<SubagentStepSnapshot> = emptyList(),
    val output: String = "",
    val error: String? = null,
    val usage: SubagentUsageSnapshot? = null,
    val totalToolSteps: Int = 0,
    val omittedSteps: Int = 0,
    val parentRunId: String = "",
    val parentToolCallId: String = "",
    val sessionScopeKey: String = "",
) {

    /** 工具调用总次数，累计值缺失时回落到步骤计数。 */
    val toolStepCount: Int
        get() = maxOf(totalToolSteps, steps.count { step -> step.kind == SubagentStepSnapshot.KIND_TOOL })

    /** 是否仍在排队或运行。 */
    val isActive: Boolean
        get() = status == STATUS_RUNNING || status == STATUS_QUEUED

    /** 是否正常完成。 */
    val isCompleted: Boolean
        get() = status == STATUS_COMPLETED

    /** 是否失败结束。 */
    val isFailed: Boolean
        get() = status == STATUS_FAILED

    /** 是否被停止。 */
    val isCancelled: Boolean
        get() = status == STATUS_CANCELLED

    /**
     * 编码完整快照。
     *
     * @return JSON 文本
     */
    fun encode(): String = json.encodeToString(this)

    /**
     * 编码完整步骤列表。
     *
     * @return JSON 文本
     */
    fun encodeSteps(): String = json.encodeToString(steps)

    /**
     * 编码用量快照。
     *
     * @return JSON 文本，无用量时为空
     */
    fun encodeUsage(): String = usage?.let { value -> json.encodeToString(value) }.orEmpty()

    /**
     * 编码受事件预算约束的快照。
     *
     * @param maxChars 序列化后的最大 UTF-16 单元数
     * @return 合法 JSON 文本
     */
    fun encodeForWire(maxChars: Int = WIRE_BUDGET_CHARS): String = boundedForWire(maxChars).encode()

    /**
     * 把快照收敛到指定序列化长度内。
     *
     * 优先保留状态、用量、累计工具次数与最近步骤，再逐级压缩长汇报、提示词与早期步骤详情，
     * 最后丢弃最早步骤并累加折叠数量，保证事件载荷始终是合法快照。
     *
     * @param maxChars 序列化后的最大 UTF-16 单元数
     * @return 预算内的快照
     */
    fun boundedForWire(maxChars: Int = WIRE_BUDGET_CHARS): SubagentActivitySnapshot {
        val budget = maxChars.coerceAtLeast(MIN_WIRE_BUDGET_CHARS)
        val preservedToolSteps = toolStepCount
        val normalizedBase = if (totalToolSteps != preservedToolSteps) {
            copy(totalToolSteps = preservedToolSteps)
        } else {
            this
        }
        if (normalizedBase.encode().length <= budget) return normalizedBase
        var candidate = normalizedBase.copy(
            subagentId = normalizedBase.subagentId.takeUtf16Safe(MAX_ID_CHARS),
            subagentType = normalizedBase.subagentType.takeUtf16Safe(MAX_TYPE_CHARS),
            description = normalizedBase.description.truncateWithEllipsis(MAX_DESCRIPTION_CHARS),
            prompt = normalizedBase.prompt.truncateWithEllipsis(MAX_PROMPT_CHARS),
            model = normalizedBase.model.takeUtf16Safe(MAX_MODEL_CHARS),
            stopReason = normalizedBase.stopReason.takeUtf16Safe(MAX_TYPE_CHARS),
            currentAction = normalizedBase.currentAction.truncateWithEllipsis(MAX_ACTION_CHARS),
            output = normalizedBase.output.truncateWithEllipsis(MAX_OUTPUT_CHARS),
            error = normalizedBase.error?.truncateWithEllipsis(MAX_ERROR_CHARS),
            parentRunId = normalizedBase.parentRunId.takeUtf16Safe(MAX_ID_CHARS),
            parentToolCallId = normalizedBase.parentToolCallId.takeUtf16Safe(MAX_ID_CHARS),
            sessionScopeKey = normalizedBase.sessionScopeKey.takeUtf16Safe(MAX_SCOPE_CHARS),
        )
        if (candidate.encode().length <= budget) return candidate
        val textTiers = listOf(6_000 to 1_500, 3_000 to 600, 1_200 to 240, 400 to 120)
        for ((outputLimit, promptLimit) in textTiers) {
            candidate = candidate.copy(
                output = candidate.output.truncateWithEllipsis(outputLimit),
                prompt = candidate.prompt.truncateWithEllipsis(promptLimit),
            )
            if (candidate.encode().length <= budget) return candidate
        }
        if (candidate.steps.isNotEmpty()) {
            val detailTiers = listOf(
                Triple(240, 800, 160),
                Triple(0, 400, 120),
                Triple(0, 120, 96),
                Triple(0, 0, 80),
            )
            for ((olderDetailLimit, recentDetailLimit, titleLimit) in detailTiers) {
                val recentStart = (candidate.steps.size - RECENT_STEPS_PRIORITY_COUNT).coerceAtLeast(0)
                candidate = candidate.copy(
                    steps = candidate.steps.mapIndexed { index, step ->
                        val detailLimit = if (index >= recentStart) recentDetailLimit else olderDetailLimit
                        step.copy(
                            id = step.id.takeUtf16Safe(MAX_ID_CHARS),
                            title = step.title.truncateWithEllipsis(titleLimit),
                            detail = step.detail.truncateWithEllipsis(detailLimit),
                            toolName = step.toolName.takeUtf16Safe(MAX_TYPE_CHARS),
                        )
                    },
                )
                if (candidate.encode().length <= budget) return candidate
            }
        }
        if (candidate.steps.isNotEmpty()) {
            val allSteps = candidate.steps
            val baseOmitted = candidate.omittedSteps
            var dropCount = 1
            while (dropCount <= allSteps.size) {
                val remaining = allSteps.subList(dropCount, allSteps.size)
                val shrunk = candidate.copy(steps = remaining, omittedSteps = baseOmitted + dropCount)
                if (shrunk.encode().length <= budget) return shrunk
                val step = ((allSteps.size - dropCount) / 3).coerceAtLeast(1)
                dropCount = if (dropCount == allSteps.size) allSteps.size + 1 else (dropCount + step).coerceAtMost(allSteps.size)
            }
            candidate = candidate.copy(steps = emptyList(), omittedSteps = baseOmitted + allSteps.size)
            if (candidate.encode().length <= budget) return candidate
        }
        candidate = candidate.copy(
            prompt = "",
            output = "",
            steps = emptyList(),
            parentRunId = "",
            parentToolCallId = "",
            sessionScopeKey = "",
        )
        var fieldLimit = 120
        while (candidate.encode().length > budget && fieldLimit > 0) {
            candidate = candidate.copy(
                subagentId = candidate.subagentId.takeUtf16Safe(fieldLimit.coerceAtMost(MAX_ID_CHARS)),
                subagentType = candidate.subagentType.takeUtf16Safe(fieldLimit.coerceAtMost(MAX_TYPE_CHARS)),
                description = candidate.description.truncateWithEllipsis(fieldLimit),
                model = candidate.model.takeUtf16Safe(fieldLimit),
                stopReason = candidate.stopReason.takeUtf16Safe(fieldLimit.coerceAtMost(MAX_TYPE_CHARS)),
                currentAction = candidate.currentAction.truncateWithEllipsis(fieldLimit),
                error = candidate.error?.truncateWithEllipsis(fieldLimit),
            )
            if (candidate.encode().length <= budget) return candidate
            fieldLimit /= 2
        }
        if (candidate.encode().length > budget) {
            candidate = SubagentActivitySnapshot(
                subagentId = candidate.subagentId.takeUtf16Safe(24),
                subagentType = candidate.subagentType.takeUtf16Safe(24).ifBlank { DEFAULT_MODE_LABEL },
                readonly = candidate.readonly,
                forked = candidate.forked,
                status = candidate.status,
                stopReason = candidate.stopReason.takeUtf16Safe(24),
                usage = candidate.usage,
                totalToolSteps = preservedToolSteps,
                omittedSteps = candidate.omittedSteps,
            )
        }
        return candidate
    }

    companion object {

        /** 排队等待并发名额。 */
        const val STATUS_QUEUED = "queued"

        /** 正在运行。 */
        const val STATUS_RUNNING = "running"

        /** 正常完成或达到步数上限后交接。 */
        const val STATUS_COMPLETED = "completed"

        /** 执行失败。 */
        const val STATUS_FAILED = "failed"

        /** 被停止或取消。 */
        const val STATUS_CANCELLED = "cancelled"

        /** 自然完成。 */
        const val STOP_COMPLETED = "completed"

        /** 达到单次步数上限。 */
        const val STOP_MAX_STEPS = "max_steps"

        /** 达到单次输出长度上限。 */
        const val STOP_MAX_TOKENS = "max_tokens"

        /** 服务商内容过滤。 */
        const val STOP_CONTENT_FILTER = "content_filter"

        /** 服务商或协议错误。 */
        const val STOP_PROVIDER_ERROR = "provider_error"

        /** 用户单独停止该子智能体。 */
        const val STOP_USER_CANCELLED = "user_cancelled"

        /** 父运行取消传播。 */
        const val STOP_PARENT_CANCELLED = "parent_cancelled"

        /** 只读模式标签。 */
        const val MODE_READONLY = "readonly"

        /** 继承历史模式标签。 */
        const val MODE_FORK = "fork"

        /** 默认模式标签。 */
        const val DEFAULT_MODE_LABEL = "subagent"

        /** 进度事件中快照的默认序列化预算。 */
        const val WIRE_BUDGET_CHARS = 12_000

        private const val MIN_WIRE_BUDGET_CHARS = 512
        private const val RECENT_STEPS_PRIORITY_COUNT = 4
        private const val MAX_ID_CHARS = 64
        private const val MAX_SCOPE_CHARS = 128
        private const val MAX_TYPE_CHARS = 48
        private const val MAX_DESCRIPTION_CHARS = 120
        private const val MAX_PROMPT_CHARS = 4_000
        private const val MAX_MODEL_CHARS = 120
        private const val MAX_ACTION_CHARS = 120
        private const val MAX_OUTPUT_CHARS = 12_000
        private const val MAX_ERROR_CHARS = 1_000

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /**
         * 计算模式标签。
         *
         * @param readonly 是否只读
         * @param forked 是否继承父历史
         * @return 模式标签
         */
        fun modeLabel(readonly: Boolean, forked: Boolean): String = when {
            forked && readonly -> "fork·ro"
            forked -> MODE_FORK
            readonly -> MODE_READONLY
            else -> DEFAULT_MODE_LABEL
        }

        /**
         * 解码快照文本。
         *
         * 非 JSON 文本、损坏内容与无身份信息的对象返回 null。
         *
         * @param raw 快照 JSON 文本
         * @return 解码后的快照，无法识别时为 null
         */
        fun decode(raw: String?): SubagentActivitySnapshot? {
            if (raw.isNullOrBlank() || !raw.trimStart().startsWith("{")) return null
            return runCatching { json.decodeFromString<SubagentActivitySnapshot>(raw) }
                .getOrNull()
                ?.takeIf {
                    it.subagentType.isNotBlank() || it.description.isNotBlank() ||
                        it.prompt.isNotBlank() || it.subagentId.isNotBlank()
                }
        }

        /**
         * 解码步骤列表。
         *
         * @param raw 步骤数组 JSON 文本
         * @return 步骤列表，无法识别时为空
         */
        fun decodeSteps(raw: String?): List<SubagentStepSnapshot> {
            if (raw.isNullOrBlank() || !raw.trimStart().startsWith("[")) return emptyList()
            return runCatching { json.decodeFromString<List<SubagentStepSnapshot>>(raw) }.getOrDefault(emptyList())
        }

        /**
         * 解码用量。
         *
         * @param raw 用量 JSON 文本
         * @return 用量，无法识别时为 null
         */
        fun decodeUsage(raw: String?): SubagentUsageSnapshot? {
            if (raw.isNullOrBlank() || !raw.trimStart().startsWith("{")) return null
            return runCatching { json.decodeFromString<SubagentUsageSnapshot>(raw) }.getOrNull()
        }
    }
}

/**
 * 按 UTF-16 单元安全截取前缀，不切开代理对。
 *
 * @param maxChars 最大 UTF-16 单元数
 * @return 截取后的文本
 */
fun String.takeUtf16Safe(maxChars: Int): String {
    if (maxChars <= 0) return ""
    if (length <= maxChars) return this
    val end = if (Character.isHighSurrogate(this[maxChars - 1])) maxChars - 1 else maxChars
    return if (end <= 0) "" else substring(0, end)
}

/**
 * 按 UTF-16 单元安全截取后缀，不切开代理对。
 *
 * @param maxChars 最大 UTF-16 单元数
 * @return 截取后的文本
 */
fun String.takeLastUtf16Safe(maxChars: Int): String {
    if (maxChars <= 0) return ""
    if (length <= maxChars) return this
    val start = length - maxChars
    val safeStart = if (Character.isLowSurrogate(this[start])) start + 1 else start
    return if (safeStart >= length) "" else substring(safeStart)
}

/**
 * 在 UTF-16 单元预算内截断并追加省略号。
 *
 * @param maxChars 最大 UTF-16 单元数
 * @return 截断后的文本
 */
fun String.truncateWithEllipsis(maxChars: Int): String {
    if (maxChars <= 0) return ""
    if (length <= maxChars) return this
    if (maxChars == 1) return takeUtf16Safe(1)
    return takeUtf16Safe(maxChars - 1) + "…"
}
