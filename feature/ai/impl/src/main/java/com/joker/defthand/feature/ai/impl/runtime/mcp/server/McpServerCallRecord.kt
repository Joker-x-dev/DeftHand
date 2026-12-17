package com.joker.defthand.feature.ai.impl.runtime.mcp.server

/**
 * 本地 MCP 服务的一条调用记录。
 *
 * 只保存允许的元数据：发生时间、客户端名称、工具名、是否成功、失败原因码与耗时；
 * 不保存请求参数、结果正文、令牌或任何凭据。
 *
 * @param atEpochMs 调用开始时间毫秒数
 * @param clientName 客户端声明的名称，缺失时为 unknown
 * @param toolName 被调用的工具名
 * @param ok 是否执行成功
 * @param code 失败原因码，成功时为 null
 * @param durationMs 调用耗时毫秒数
 * @author Joker.X
 */
data class McpServerCallRecord(
    /** 调用开始时间毫秒数。 */
    val atEpochMs: Long,
    /** 客户端声明的名称。 */
    val clientName: String,
    /** 被调用的工具名。 */
    val toolName: String,
    /** 是否执行成功。 */
    val ok: Boolean,
    /** 失败原因码。 */
    val code: String?,
    /** 调用耗时毫秒数。 */
    val durationMs: Long,
)
