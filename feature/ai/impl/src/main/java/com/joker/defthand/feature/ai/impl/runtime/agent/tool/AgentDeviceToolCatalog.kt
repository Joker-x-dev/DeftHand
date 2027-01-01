package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 设备直接控制工具目录。
 *
 * 声明设备直接控制工具：手电筒、声音状态、设备状态、联网信息、应用信息、媒体控制与占用排行。
 * 占用排行需要高级服务，目录按工具需求注册表和调用场景决定是否发布。
 *
 * 系统控制工具与需要敏感权限的设备工具由系统控制、设备敏感读取、设备敏感操作分区承载，不进入本目录；
 * 分组开关 [AgentToolCatalogOptions.deviceDirectTools] 关闭时整个分区不参与发布。
 *
 * @author Joker.X
 */
internal class AgentDeviceToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.DEVICE_DIRECT

    /**
     * 列出设备直接控制工具条目。
     *
     * @param options 目录开关，关闭设备直接控制分组时返回空列表
     * @param capabilities 当前设备能力快照，可直接控制工具不按其收窄
     * @return 设备直接控制工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.deviceDirectTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.GET_FLASHLIGHT,
                description = "查询手电筒实际状态及是否被相机占用。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_FLASHLIGHT,
                description = "开启或关闭手电筒并通过系统回调验证；已处于目标状态时不重复切换。",
                properties = mapOf(
                    "enabled" to AgentToolSchema.boolean("目标状态，true 开启，false 关闭。"),
                ),
                required = listOf("enabled"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_SOUND_STATE,
                description = "读取各类音量、响铃及勿扰状态。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.DEVICE_STATUS,
                description = "读取电池、内存、存储、系统版本与开机时长。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.NETWORK_INFO,
                description = "读取当前联网方式、联网验证状态和当前 Wi‑Fi 基本信息，不返回保存的密码。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.INSPECT_APP,
                description = DESCRIPTION_INSPECT_APP,
                properties = mapOf(
                    "package_name" to AgentToolSchema.text("精确 Android 包名", maxLength = 255),
                    "user_id" to AgentToolSchema.userId(),
                    "permission_offset" to AgentToolSchema.integer(
                        "请求权限列表的起始索引，默认 0",
                        minimum = 0,
                        maximum = Int.MAX_VALUE,
                    ),
                    "permission_limit" to AgentToolSchema.integer(
                        "最多返回权限数量，默认 100",
                        minimum = 1,
                        maximum = 200,
                    ),
                ),
                required = listOf("package_name"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.MEDIA_CONTROL,
                description = "直接控制当前媒体会话，不要操作播放器 GUI。",
                properties = mapOf(
                    "action" to AgentToolSchema.enumString(
                        "媒体动作",
                        "play",
                        "pause",
                        "play_pause",
                        "next",
                        "previous",
                        "stop",
                    ),
                ),
                required = listOf("action"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.TOP_MEMORY_APPS,
                description = "按当前 RSS 列出内存占用最高的进程。",
                properties = mapOf(
                    "limit" to AgentToolSchema.integer("最多返回数量，默认 10", minimum = 1, maximum = 30),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.TOP_STORAGE_APPS,
                description = "按应用、数据与缓存合计列出存储占用最高的应用。",
                properties = mapOf(
                    "limit" to AgentToolSchema.integer("最多返回数量，默认 10", minimum = 1, maximum = 30),
                ),
            ),
        )
    }

    /** 设备直接控制工具面向模型的用途说明。 */
    private companion object {

        /** 应用信息查询。 */
        const val DESCRIPTION_INSPECT_APP =
            "读取当前 Android 用户中指定应用的版本、UID、安装来源与路径、启用状态和请求权限，" +
                "不要求应用具有桌面入口。只支持 DeftHand 所属用户，不跨工作资料查询。" +
                "权限列表按 permission_offset/permission_limit 分页。"
    }
}
