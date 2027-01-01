package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 单个工具执行器契约。
 *
 * 聚合器按工具名分派到本类型，参数解码与结果封送统一由基类完成：解码失败转换为
 * INVALID_ARGUMENTS 失败结果，具体工具只需实现 [invoke] 的业务逻辑并返回结构化结果。
 * 参数类型由各工具与工具目录 Schema 一一对应，Schema 变化必须同步修改对应参数类型。
 *
 * @param A 工具参数类型
 * @author Joker.X
 */
internal abstract class AgentToolHandler<A : Any>(
    /** 工具名，与需求注册表登记名一致。 */
    val name: String,
    private val argumentsSerializer: KSerializer<A>,
) {

    /**
     * 解码参数并执行工具。
     *
     * @param arguments 工具调用参数 JSON
     * @return 工具执行结果
     * @author Joker.X
     */
    suspend fun execute(arguments: JsonObject): AgentToolOutcome {
        val decoded = try {
            AgentToolArguments.decode(argumentsSerializer, arguments)
        } catch (failure: IllegalArgumentException) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "参数不符合 " + name + " 的 Schema：" + failure.message.orEmpty(),
            )
        }
        return invalidOperation(decoded) ?: invoke(decoded)
    }

    /**
     * 在申请系统权限前复用实际执行器的参数解码与无副作用校验。
     * @param arguments 本次工具参数
     * @return 拒绝原因，空引用表示可以继续
     */
    fun preflight(arguments: JsonObject): AgentToolOutcome? {
        val decoded = try {
            AgentToolArguments.decode(argumentsSerializer, arguments)
        } catch (_: IllegalArgumentException) {
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, "参数不符合 $name 的 Schema。")
        }
        return invalidOperation(decoded)
    }

    /**
     * 检查无需执行设备操作即可判定的参数限制。
     * @param arguments 已解码参数
     * @return 失败结果，通过时为空引用
     */
    protected open fun invalidOperation(arguments: A): AgentToolOutcome? = null

    /**
     * 执行工具业务逻辑。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    protected abstract suspend fun invoke(arguments: A): AgentToolOutcome
}

/**
 * 工具参数解码入口。
 *
 * 统一 JSON 解析配置：字符串与数字按 Schema 严格匹配，接受模型给出的宽松 JSON 写法，
 * 但不忽略 Schema 未声明的字段，避免模型臆造参数被静默丢弃。
 *
 * @author Joker.X
 */
internal object AgentToolArguments {

    /** 解码用 JSON 实例。 */
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = false
    }

    /**
     * 按工具参数序列化解码参数。
     *
     * @param serializer 参数序列化器
     * @param arguments 参数 JSON
     * @return 解码后的参数
     * @throws IllegalArgumentException 参数缺失、类型不符或枚举取值非法时
     * @author Joker.X
     */
    fun <A : Any> decode(
        serializer: KSerializer<A>,
        arguments: JsonObject,
    ): A = json.decodeFromJsonElement(serializer, arguments)

    /**
     * 解析工具调用参数文本。
     *
     * 空文本按无参数处理；非对象 JSON 与非法 JSON 返回 null，由调用方给出结构化失败。
     *
     * @param raw 参数文本
     * @return 参数 JSON 对象，无法解析时为 null
     * @author Joker.X
     */
    fun parse(raw: String): JsonObject? {
        if (raw.isBlank()) return JsonObject(emptyMap())
        return runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }
}
