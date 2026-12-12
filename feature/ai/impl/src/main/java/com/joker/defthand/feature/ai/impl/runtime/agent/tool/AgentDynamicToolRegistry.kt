package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject

/**
 * 运行期登记的外部工具执行器。
 *
 * 外部工具（如 MCP 工具）的参数 Schema 由服务端声明，无法在编译期生成类型化序列化器，
 * 因此执行入口直接接收参数 JSON 并返回结果文本。执行器是否存在同时决定工具能否发布：
 * 未提供执行器的登记项视为尚未接入执行层，不进入模型可见目录。
 *
 * @author Joker.X
 */
internal fun interface AgentDynamicToolExecutor {

    /**
     * 执行一次外部工具调用。
     *
     * @param arguments 工具参数 JSON 对象
     * @return 面向模型的执行结果文本
     * @author Joker.X
     */
    suspend fun execute(arguments: JsonObject): String
}

/**
 * 运行期登记的外部工具契约。
 *
 * 名称、说明、参数 Schema 与执行条件全部由登记方提供，工具目录只负责汇总、过滤与转换，
 * 不内置任何外部工具声明。
 *
 * @param name 工具名，需与需求注册表登记名一致
 * @param description 面向模型的用途说明
 * @param parameters 参数 JSON Schema，须为对象形态
 * @param requirement 执行条件声明，登记时同步写入需求注册表
 * @param executor 执行器，为 null 表示尚未接入执行层
 * @author Joker.X
 */
internal data class AgentDynamicToolRegistration(
    val name: String,
    val description: String,
    val parameters: JsonObject,
    val requirement: LocalToolRequirement,
    val executor: AgentDynamicToolExecutor? = null,
) {

    /** 是否已接入执行层，未接入的工具不发布给模型。 */
    val attached: Boolean
        get() = executor != null
}

/**
 * 动态工具来源契约。
 *
 * 工具目录只读取当前登记快照，不感知来源是连接中的外部服务还是本地替身，便于按来源替换实现。
 *
 * @author Joker.X
 */
internal fun interface AgentDynamicToolSource {

    /**
     * 读取当前登记的外部工具快照。
     *
     * @return 按登记顺序排列的工具注册项
     * @author Joker.X
     */
    fun registrations(): List<AgentDynamicToolRegistration>

    /** 动态工具来源的装配入口。 */
    companion object {

        /** 不含外部工具的空来源。 */
        val NONE: AgentDynamicToolSource = AgentDynamicToolSource { emptyList() }
    }
}

/**
 * 动态工具注册表。
 *
 * 与 [AgentToolRequirementRegistry] 配合工作：登记时先校验内置工具名冲突，再把执行条件写入需求注册表，
 * 使目录发布与执行前复核读取同一份声明；注销时同步清理两侧状态，避免残留声明把已断开的工具
 * 继续判定为可发布。
 *
 * 内置工具声明优先，同名外部工具不会被登记；外部工具之间同名时以最新声明覆盖。
 * 注册与注销由外部连接的建立与断开并发驱动，登记快照、写入与移除在同一把锁内完成，
 * 读取方拿到的是独立副本，登记变化不会修改已返回的列表。
 *
 * @param requirements 工具需求注册表
 * @author Joker.X
 */
@Singleton
internal class AgentDynamicToolRegistry @Inject constructor(
    private val requirements: AgentToolRequirementRegistry,
) : AgentDynamicToolSource {

    /** 串行化登记、注销与快照读取的锁。 */
    private val lock = Any()

    /** 工具名到注册项的映射，保留登记顺序。 */
    private val registrationsByName = LinkedHashMap<String, AgentDynamicToolRegistration>()

    /**
     * 登记或覆盖一个外部工具。
     *
     * @param registration 外部工具契约
     * @return 登记成功时为 true；与内置工具同名被拒绝时为 false
     * @throws IllegalArgumentException 工具名为空白时
     * @author Joker.X
     */
    fun register(registration: AgentDynamicToolRegistration): Boolean {
        require(registration.name.isNotBlank()) { "工具名不能为空白" }
        // 内置工具声明优先，运行期登记不得覆盖同名声明。
        if (registration.name in AgentToolRequirementDefinitions.staticToolNames) {
            AppLogger.e("动态工具与内置工具同名，拒绝登记：name=" + registration.name)
            return false
        }
        // 需求声明与注册项在同一把锁内写入，读取方拿到注册项时权限声明即可见。
        synchronized(lock) {
            requirements.register(registration.name, registration.requirement)
            registrationsByName[registration.name] = registration
        }
        return true
    }

    /**
     * 注销一个外部工具。
     *
     * @param name 工具名
     * @return 被移除的注册项；未登记或为内置工具时为 null
     * @author Joker.X
     */
    fun unregister(name: String): AgentDynamicToolRegistration? {
        if (name in AgentToolRequirementDefinitions.staticToolNames) {
            AppLogger.e("内置工具声明不可注销：name=" + name)
            return null
        }
        // 需求声明与注册项成对清理，防止断开的工具继续通过能力复核。
        return synchronized(lock) {
            val removed = registrationsByName.remove(name) ?: return@synchronized null
            requirements.unregister(name)
            removed
        }
    }

    /**
     * 读取当前登记的外部工具快照。
     *
     * @return 按登记顺序排列的注册项副本
     * @author Joker.X
     */
    override fun registrations(): List<AgentDynamicToolRegistration> =
        synchronized(lock) { registrationsByName.values.toList() }
}
