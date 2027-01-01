package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.app.NotificationManager
import android.content.Context
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 把 DeftHand 本地工具投影为本地 MCP 服务的工具。
 *
 * 可见范围同时受三重约束：工具目录按设备能力与用户工具开关裁剪后的可用条目、手机主人开放的对外分级、
 * 以及固定的对外归类映射。目录中的记忆、技能、子代理、自动化任务与外部 MCP 工具不会发布。
 * 调用记录只保存工具名、客户端名称、结果码与耗时，不保存参数、结果正文与令牌。
 *
 * @param context 应用上下文
 * @param settings 读取当前服务配置
 * @param availability 工具可发布范围计算
 * @param requirementRegistry 工具需求注册表
 * @param session 外部调用共享的执行会话
 * @param confirm 敏感调用确认入口
 * @param onCall 调用记录回调
 * @author Joker.X
 */
internal class McpServerToolBridge(
    private val context: Context,
    private val settings: () -> McpServerHostSettings,
    private val availability: McpServerCatalogAvailability,
    private val requirementRegistry: AgentToolRequirementRegistry,
    private val session: () -> McpExternalSession,
    private val confirm: (clientName: String, toolName: String, tier: McpExposureTier) -> McpServerConfirmation.Outcome,
    private val onCall: (McpServerCallRecord) -> Unit,
) : McpServerBackend {

    /** 服务在握手与能力发现时返回的使用说明。 */
    override val instructions: String =
        "DeftHand 将这台 Android 手机的系统能力以工具形式开放。可用工具由手机主人在 DeftHand 中按风险分级授权；" +
            "部分敏感工具每次调用都需要手机主人在手机上确认，被拒绝时返回 isError 与 USER_DENIED，不要重复请求。" +
            "工具结果是 JSON 文本，ok=false 时读取 code 与 message 自行纠正。涉及当前时间或相对日期时先调用 get_current_context。"

    /** 构造对外发布的 MCP 工具清单。 */
    override fun tools(): JsonArray {
        return buildJsonArray {
            exposedFunctions().forEach { descriptor ->
                val schema = descriptor.schema
                val parameters = (schema?.get("function") as? JsonObject)?.get("parameters") as? JsonObject
                add(
                    buildJsonObject {
                        put("name", descriptor.name)
                        put("description", descriptor.description)
                        put("inputSchema", parameters ?: buildJsonObject { put("type", "object") })
                    },
                )
            }
        }
    }

    /** 执行一次对外工具调用，并记录不含敏感内容的调用信息。 */
    override fun callTool(name: String, arguments: JsonObject, clientName: String): JsonObject? {
        val descriptor = exposedFunctions().firstOrNull { it.name == name } ?: return null
        val startedAt = System.currentTimeMillis()
        val client = clientName.ifBlank { "unknown" }.take(MAX_CLIENT_NAME_CHARS)
        val tier = requireNotNull(McpServerToolPolicy.tierOf(descriptor.name))
        // 只有通知权限可用且用户主动关闭确认时才跳过敏感确认；通知不可用时必须走确认并被拦截为不可用
        if (McpServerCallPolicy.requiresConfirmation(tier, settings().confirmSensitive, notificationsEnabled())) {
            val outcome = confirm(client, descriptor.name, tier)
            if (outcome != McpServerConfirmation.Outcome.ALLOWED) {
                val code = if (outcome == McpServerConfirmation.Outcome.UNAVAILABLE) {
                    "CONFIRMATION_UNAVAILABLE"
                } else {
                    "USER_DENIED"
                }
                val message = if (outcome == McpServerConfirmation.Outcome.UNAVAILABLE) {
                    "DeftHand 无法在手机上弹出确认通知（通知权限未开启），本次未执行"
                } else {
                    "手机主人拒绝或未在时限内确认本次调用，本次未执行；不要自动重试"
                }
                onCall(McpServerCallRecord(startedAt, client, descriptor.name, false, code, System.currentTimeMillis() - startedAt))
                return errorResult(code, message)
            }
        }
        // 确认等待期间权限、分级或工具开关可能已变化，执行前按最新配置重新复核
        val current = exposedFunctions().firstOrNull { it.name == name }
        if (current == null) {
            onCall(
                McpServerCallRecord(
                    startedAt, client, descriptor.name, false, "TOOL_NOT_AVAILABLE", System.currentTimeMillis() - startedAt,
                ),
            )
            return errorResult("TOOL_NOT_AVAILABLE", "该操作未在当前 DeftHand MCP 分级或设备能力中开放")
        }
        // 等待确认期间冻结占用 GUI 控制权的工具，避免外部调用绕过确认读取或操作屏幕
        if (requirementRegistry.requiresGuiControl(descriptor.name) && McpServerConfirmation.hasPending()) {
            onCall(
                McpServerCallRecord(
                    startedAt, client, descriptor.name, false, "CONFIRMATION_PENDING", System.currentTimeMillis() - startedAt,
                ),
            )
            return errorResult("CONFIRMATION_PENDING", "手机主人正在确认一项敏感调用，确认结束前屏幕工具暂不可用；稍后重试")
        }
        var content: String? = null
        val mapped: JsonObject = try {
            // 调用期间只允许收窄策略，不能因其他请求开启权限而自动提权。
            val initial = settings()
            val result = session().execute(name, arguments) { source ->
                initial.allows(source) && settings().allows(source)
            }
            content = result.content
            toCallToolResult(result)
        } catch (_: McpServerStoppedException) {
            errorResult("CANCELLED", "DeftHand MCP 调用已取消：服务已停止或访问令牌已更新")
        } catch (failure: Exception) {
            AppLogger.d("本地 MCP 工具调用异常", "name=" + descriptor.name + ", type=" + failure.javaClass.simpleName)
            errorResult("TOOL_EXECUTION_FAILED", "工具执行异常：" + failure.javaClass.simpleName)
        }
        val payload = runCatching { Json.parseToJsonElement(content ?: "{}") as? JsonObject }.getOrNull()
        val resultCode = payload?.let { obj -> obj.stringOrNull("code")?.takeIf { it.isNotBlank() } }
        val isError = (mapped["isError"] as? JsonPrimitive)?.booleanOrNull == true
        onCall(
            McpServerCallRecord(
                atEpochMs = startedAt,
                clientName = client,
                toolName = descriptor.name,
                ok = !isError,
                code = resultCode,
                durationMs = System.currentTimeMillis() - startedAt,
            ),
        )
        return mapped
    }

    /** 计算当前允许对外发布的本机工具。 */
    private fun exposedFunctions(): List<AgentToolDescriptor> =
        availability.exposedFunctions(settings())

    /** 判断系统通知是否可用。 */
    private fun notificationsEnabled(): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    companion object {
        /** 客户端名称最大保存字符数。 */
        const val MAX_CLIENT_NAME_CHARS = 80
        /** 随结果返回的图片字节总预算。 */
        const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

        /**
         * 构造带失败原因码的工具错误结果。
         *
         * @param code 稳定失败原因码
         * @param message 面向客户端的失败说明
         * @return CallToolResult，isError 为 true
         */
        fun errorResult(code: String, message: String): JsonObject = buildJsonObject {
            val text = buildJsonObject {
                put("ok", false)
                put("code", code)
                put("message", message)
            }.toString()
            put(
                "content",
                buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", text) })
                },
            )
            put("isError", true)
        }

        /**
         * 把工具执行结果转换为 MCP CallToolResult。
         *
         * 文本结果原样作为 text 内容；data URL 形式的 base64 图片拆为 image 内容，超出字节预算或格式不符的图片只计数。
         *
         * @param result 工具执行结果
         * @return CallToolResult 对象
         */
        fun toCallToolResult(result: ToolResult): JsonObject {
            val payload = runCatching { Json.parseToJsonElement(result.content) as? JsonObject }.getOrNull()
            val content = buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", result.content) })
                var imageBytes = 0
                var omitted = 0
                result.images.forEach { image ->
                    val reference = image.reference
                    val comma = reference.indexOf(',')
                    val header = if (reference.startsWith("data:") && comma > 0) reference.substring(5, comma) else null
                    if (header == null || !header.endsWith(";base64") || imageBytes + image.bytes > MAX_IMAGE_BYTES) {
                        omitted++
                        return@forEach
                    }
                    imageBytes += image.bytes
                    add(
                        buildJsonObject {
                            put("type", "image")
                            put("mimeType", header.removeSuffix(";base64"))
                            put("data", reference.substring(comma + 1))
                        },
                    )
                }
                if (omitted > 0) {
                    add(buildJsonObject { put("type", "text"); put("text", "[$omitted 张图片未随结果返回]") })
                }
            }
            val isError = payload?.let { obj -> (obj["ok"] as? JsonPrimitive)?.booleanOrNull == false } == true
            return buildJsonObject {
                put("content", content)
                put("isError", isError)
            }
        }
    }
}
