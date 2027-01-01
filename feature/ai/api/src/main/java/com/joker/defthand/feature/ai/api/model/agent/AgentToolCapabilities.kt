package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.JsonObject

/**
 * 工具能力与目录开关契约。
 *
 * [AgentToolCapabilities] 描述单轮运行冻结的设备能力，用于在发布目录与执行工具前判定可用性；
 * [AgentToolDescriptor] 与 [AgentToolCatalogOptions] 描述工具目录条目及其运行时开关，支撑设置页
 * 逐个启用或禁用工具。能力快照只描述现状，不包含用户开关，也不触发授权请求；
 * 目录过滤与执行前复核共用同一份快照。
 *
 * @param rootAvailable 当前已连接的执行服务是否为 Root 身份
 * @param shellAvailable 当前已连接的执行服务是否为 Shell 身份
 * @param lsposedAvailable LSPosed 桥接是否可用
 * @param accessibilityAvailable 无障碍服务是否可用
 * @param accessibilityRecoveryAvailable 无障碍保护通道是否可用
 * @param notificationsAllowed 通知历史读取权限是否可用
 * @param usageAllowed 应用使用情况访问权限是否可用
 * @param locationAllowed 定位权限是否可用
 * @param colorOs 当前设备是否 ColorOS 系
 * @param calendarReadable 日历读取权限是否可用
 * @param calendarWritable 日历写入权限是否可用
 * @param flashlightAvailable 设备是否具备闪光灯
 * @param hotspotAvailable 设备是否支持个人热点
 * @param nfcAvailable 设备是否具备 NFC
 * @param nightLightAvailable 设备是否支持夜间模式
 * @param visionAvailable 当前模型是否具备图片输入能力
 * @author Joker.X
 */
data class AgentToolCapabilities(
    val rootAvailable: Boolean,
    val lsposedAvailable: Boolean = false,
    val accessibilityAvailable: Boolean = true,
    val accessibilityRecoveryAvailable: Boolean = false,
    val notificationsAllowed: Boolean = true,
    val usageAllowed: Boolean = true,
    val locationAllowed: Boolean = true,
    val colorOs: Boolean = true,
    val calendarReadable: Boolean = true,
    val calendarWritable: Boolean = true,
    val flashlightAvailable: Boolean = true,
    val hotspotAvailable: Boolean = true,
    val nfcAvailable: Boolean = true,
    val nightLightAvailable: Boolean = true,
    val visionAvailable: Boolean = true,
    val shellAvailable: Boolean = false,
) {

    /** 当前存在受支持的高级执行身份。 */
    val privilegeAvailable: Boolean get() = shellAvailable || rootAvailable

    /**
     * 判定工具在当前能力下是否不可用。
     *
     * @param toolName 工具名
     * @param registry 工具需求注册表
     * @return 不可用原因码，可用时为 null
     * @author Joker.X
     */
    fun unavailableCode(
        toolName: String,
        registry: AgentToolRequirementRegistry,
    ): String? {
        if (toolName in FLASHLIGHT_TOOLS && !flashlightAvailable) return CODE_DEVICE_UNSUPPORTED
        if (toolName in HOTSPOT_TOOLS && !hotspotAvailable) return CODE_DEVICE_UNSUPPORTED
        val requirement = registry.find(toolName) ?: return CODE_UNKNOWN_TOOL
        if (requirement.execution == ToolExecutionAccess.UNIMPLEMENTED) return CODE_BACKEND_UNAVAILABLE
        if (requirement.rootRequirement == RootRequirement.REQUIRED && !rootAvailable) {
            return CODE_ROOT_REQUIRED
        }
        if (requirement.lsposedRequirement == LsposedRequirement.REQUIRED && !lsposedAvailable) {
            return CODE_LSPOSED_REQUIRED
        }
        if (requirement.colorOs && !colorOs) return CODE_DEVICE_UNSUPPORTED
        if (requirement.accessibility && !accessibilityAvailable && !accessibilityRecoveryAvailable) {
            return CODE_ACCESSIBILITY_UNAVAILABLE
        }
        val systemIssue = when (requirement.systemAccess) {
            ToolSystemAccess.CALENDAR_READ -> {
                if (calendarReadable) null else CODE_CALENDAR_PERMISSION_REQUIRED
            }

            ToolSystemAccess.CALENDAR_WRITE -> {
                if (calendarWritable) null else CODE_CALENDAR_PERMISSION_REQUIRED
            }

            ToolSystemAccess.NONE -> null
            ToolSystemAccess.NOTIFICATIONS -> if (notificationsAllowed) null else CODE_NOTIFICATION_ACCESS_REQUIRED
            ToolSystemAccess.USAGE -> if (usageAllowed) null else CODE_APP_USAGE_ACCESS_REQUIRED
            ToolSystemAccess.LOCATION -> if (locationAllowed) null else CODE_LOCATION_PERMISSION_REQUIRED
        }
        if (systemIssue != null) return systemIssue
        return if (requirement.execution == ToolExecutionAccess.PRIVILEGED && !privilegeAvailable) {
            CODE_PRIVILEGE_REQUIRED
        } else {
            null
        }
    }

    companion object {

        /** 高级服务未连接或身份未知。 */
        const val CODE_PRIVILEGE_REQUIRED = "PRIVILEGE_REQUIRED"

        /** 工具缺少可用实现。 */
        const val CODE_BACKEND_UNAVAILABLE = "BACKEND_NOT_AVAILABLE"


        /** 设备不支持该工具。 */
        const val CODE_DEVICE_UNSUPPORTED = "DEVICE_UNSUPPORTED"

        /** 工具未在需求注册表登记。 */
        const val CODE_UNKNOWN_TOOL = "UNKNOWN_TOOL"

        /** 缺少 Root 权限。 */
        const val CODE_ROOT_REQUIRED = "ROOT_REQUIRED"

        /** 缺少 LSPosed 框架。 */
        const val CODE_LSPOSED_REQUIRED = "LSPOSED_REQUIRED"

        /** 无障碍服务不可用。 */
        const val CODE_ACCESSIBILITY_UNAVAILABLE = "ACCESSIBILITY_UNAVAILABLE"

        /** 缺少日历权限。 */
        const val CODE_CALENDAR_PERMISSION_REQUIRED = "CALENDAR_PERMISSION_REQUIRED"

        /** 缺少通知访问权限。 */
        const val CODE_NOTIFICATION_ACCESS_REQUIRED = "NOTIFICATION_ACCESS_REQUIRED"

        /** 缺少应用使用情况访问权限。 */
        const val CODE_APP_USAGE_ACCESS_REQUIRED = "APP_USAGE_ACCESS_REQUIRED"

        /** 缺少定位权限。 */
        const val CODE_LOCATION_PERMISSION_REQUIRED = "LOCATION_PERMISSION_REQUIRED"

        /** 依赖闪光灯能力的工具。 */
        private val FLASHLIGHT_TOOLS = setOf("get_flashlight", "set_flashlight")

        /** 依赖个人热点能力的工具。 */
        private val HOTSPOT_TOOLS = setOf("get_hotspot", "set_hotspot")
    }
}

/**
 * 工具目录条目。
 *
 * 目录条目是设置页与模型目录的共同数据来源，[enabled] 表示该工具是否允许发布给模型，
 * [sensitive] 表示原始参数与结果是否禁止进入持久会话。
 *
 * @param name 工具名，对应模型 function name
 * @param description 面向模型的能力说明
 * @param enabled 是否启用，false 时不进入模型工具目录
 * @param sensitive 是否为敏感工具，true 时原始参数与结果不写入持久会话
 * @param requirement 执行条件声明
 * @param external 是否为外部注册工具，如 MCP 工具
 * @param schema 发布给模型的 JSON Schema，尚未生成时为 null
 * @param group 工具分组的中文名称，供工具目录索引展示
 * @author Joker.X
 */
data class AgentToolDescriptor(
    val name: String,
    val description: String = "",
    val enabled: Boolean = true,
    val sensitive: Boolean = false,
    val requirement: LocalToolRequirement = LocalToolRequirement(RootRequirement.NONE),
    val external: Boolean = false,
    val schema: JsonObject? = null,
    val group: String = "",
)

/**
 * 工具目录构建条件。
 *
 * 对应 Eta `AgentToolCatalog.build` 的入参，把工具分组开关与单工具禁用集合收敛为同一份数据，
 * 供设置页保存、Agent 循环构建目录与调试输出复用。
 *
 * @param terminalTools 是否发布文件与终端类工具
 * @param browserTools 是否发布网页与浏览器类工具
 * @param deviceDirectTools 是否发布设备直接控制类工具
 * @param deviceSensitiveReadTools 是否发布设备敏感读取类工具
 * @param deviceSensitiveActionTools 是否发布设备敏感操作类工具
 * @param skillGitHubDiscovery 是否发布技能 GitHub 发现工具
 * @param skillGitHubInstall 是否发布技能 GitHub 安装工具
 * @param memoryTools 是否发布记忆工具
 * @param memoryWritable 是否允许写入记忆
 * @param localWebSearch 是否发布本地网页搜索工具
 * @param subagentTools 是否发布子代理工具
 * @param disabledTools 运行时禁用的单工具名集合
 * @param compactMode 是否只下发元工具和工具目录，其余工具按需加载
 * @param imageGenTools 是否发布生图工具，由 AI 生图开关决定
 * @author Joker.X
 */
data class AgentToolCatalogOptions(
    val terminalTools: Boolean = false,
    val browserTools: Boolean = true,
    val deviceDirectTools: Boolean = true,
    val deviceSensitiveReadTools: Boolean = false,
    val deviceSensitiveActionTools: Boolean = false,
    val skillGitHubDiscovery: Boolean = false,
    val skillGitHubInstall: Boolean = false,
    val memoryTools: Boolean = false,
    val memoryWritable: Boolean = true,
    val localWebSearch: Boolean = true,
    val subagentTools: Boolean = true,
    val disabledTools: Set<String> = emptySet(),
    val compactMode: Boolean = false,
    val imageGenTools: Boolean = false,
    /** 主对话是否发布定时任务管理工具；定时任务自身运行与子代理默认不发布。 */
    val scheduledTaskManage: Boolean = false,
    /** 定时任务无人值守运行期间是否发布自身的记事本与交付上报工具。 */
    val scheduledTaskSelfRun: Boolean = false,
    /** 是否发布外部 MCP 工具；无人值守任务关闭后只剩内置工具。 */
    val mcpTools: Boolean = true,
    /** 是否发布 GUI 与无障碍界面工具；无人值守任务默认关闭。 */
    val guiTools: Boolean = true,
    /** 仅前台主对话可以发布需要用户补授权的内置工具。 */
    val interactiveAuthorization: Boolean = false,
) {

    /**
     * 判断单个工具是否处于启用状态。
     *
     * @param toolName 工具名
     * @return 未在禁用集合中时为 true
     * @author Joker.X
     */
    fun isToolEnabled(toolName: String): Boolean = toolName !in disabledTools
}