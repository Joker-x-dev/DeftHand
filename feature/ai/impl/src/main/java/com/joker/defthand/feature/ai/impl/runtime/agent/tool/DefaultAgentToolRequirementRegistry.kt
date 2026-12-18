package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 工具需求注册表默认实现。
 *
 * 初始化阶段装载 [AgentToolRequirementDefinitions] 的静态登记项，此后允许外部动态工具
 * （如 MCP 工具）在连接建立时登记、断开时注销。注册表是全局共享的运行期状态，
 * 因此以 [Singleton] 注入而不是全局可变单例；内部使用并发映射，读取与登记可以并行发生。
 *
 * 静态登记项与运行期登记项分开存放，静态声明优先：登记同名内置工具被拒绝并记录日志，
 * 注销内置工具不会生效；运行期登记项之间同名时以最新声明覆盖。未登记的工具不能发布到模型目录，
 * [find] 返回空即表示不可发布。
 *
 * @author Joker.X
 */
@Singleton
internal class DefaultAgentToolRequirementRegistry @Inject constructor() : AgentToolRequirementRegistry {

    /** 静态工具名到权限声明的映射，运行期不可修改。 */
    private val staticRequirements: Map<String, LocalToolRequirement> = AgentToolRequirementDefinitions.build()

    /** 运行期登记的工具名到权限声明的映射。 */
    private val dynamicRequirements = ConcurrentHashMap<String, LocalToolRequirement>()


    /** 已登记的工具名集合，返回静态与运行期登记的当前快照。 */
    override val toolNames: Set<String>
        get() = staticRequirements.keys + dynamicRequirements.keys

    /**
     * 登记或覆盖运行期工具的执行条件。
     *
     * 静态工具声明优先：工具名与内置工具相同时拒绝登记并记录日志，注册表保持内置声明不变。
     *
     * @param name 工具名
     * @param requirement 执行条件声明
     * @throws IllegalArgumentException 工具名为空白时
     * @author Joker.X
     */
    override fun register(name: String, requirement: LocalToolRequirement) {
        require(name.isNotBlank()) { "工具名不能为空白" }
        if (name in staticRequirements) {
            AppLogger.e("拒绝运行期覆盖内置工具声明：name=" + name)
            return
        }
        dynamicRequirements[name] = requirement
    }

    /**
     * 注销运行期工具的执行条件。
     *
     * 内置工具的静态声明不可注销；未登记或只能由静态声明的工具名返回 null。
     *
     * @param name 工具名
     * @return 被移除的执行条件声明，未登记或为内置工具时为 null
     * @author Joker.X
     */
    override fun unregister(name: String): LocalToolRequirement? {
        if (name in staticRequirements) {
            AppLogger.e("内置工具声明不可注销：name=" + name)
            return null
        }
        return dynamicRequirements.remove(name)
    }

    /**
     * 查询工具的执行条件声明。
     *
     * @param name 工具名
     * @return 执行条件声明，未登记时为 null
     * @author Joker.X
     */
    override fun find(name: String): LocalToolRequirement? =
        staticRequirements[name] ?: dynamicRequirements[name]

    /**
     * 查询工具的 Root 权限要求等级。
     *
     * @param name 工具名
     * @return Root 权限要求等级
     * @throws IllegalArgumentException 工具未登记时
     * @author Joker.X
     */
    override fun rootRequirement(name: String): RootRequirement =
        requireNotNull(find(name)) { "未登记的工具：" + name }.rootRequirement

    /**
     * 判断工具是否依赖无障碍服务。
     *
     * @param name 工具名
     * @return 依赖无障碍服务时为 true
     * @author Joker.X
     */
    override fun requiresAccessibility(name: String): Boolean = find(name)?.accessibility == true

    /**
     * 判断工具是否占用 GUI 控制权。
     *
     * @param name 工具名，允许为空
     * @return 占用 GUI 控制权时为 true
     * @author Joker.X
     */
    override fun requiresGuiControl(name: String?): Boolean = find(name ?: return false)?.gui == true

    /**
     * 判断工具执行前是否必须取得新的屏幕观察。
     *
     * @param name 工具名
     * @return 需要新观察时为 true
     * @author Joker.X
     */
    override fun requiresFreshObservation(name: String): Boolean = find(name)?.freshObservation == true
}
