package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import kotlinx.coroutines.flow.StateFlow

/**
 * MCP 服务器配置仓库契约。
 *
 * 向 MCP 服务器页与连接管理提供唯一的配置来源：页面只订阅 [servers] 并调用更新方法，不直接
 * 读取键值存储；连接管理按配置的启用状态与地址决定连接、刷新与断开。
 *
 * 新增、更新、删除与启停都以「先持久化、成功后再更新内存状态」的方式生效，失败时保留原值，
 * 避免界面展示未持久化的配置。失败以 [Result] 返回，不向调用方抛裸异常。
 *
 * @author Joker.X
 */
interface McpServerRepository {

    /**
     * 已保存的服务器列表。
     *
     * 初始值为空集合；读取完成后切换为已保存内容。
     */
    val servers: StateFlow<List<McpServerConfig>>

    /**
     * 新增服务器。
     *
     * 标识为空时由仓库分配；标识已存在时按更新处理，不产生重复条目。
     *
     * @param config 待保存的配置
     * @return 保存结果，成功时携带分配标识后的配置
     * @author Joker.X
     */
    suspend fun addServer(config: McpServerConfig): Result<McpServerConfig>

    /**
     * 更新已保存的服务器。
     *
     * 按 [McpServerConfig.id] 定位条目，标识不存在时按新增处理。
     *
     * @param config 待保存的配置
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun updateServer(config: McpServerConfig): Result<Unit>

    /**
     * 删除服务器。
     *
     * @param serverId 服务器标识
     * @return 删除结果
     * @author Joker.X
     */
    suspend fun deleteServer(serverId: String): Result<Unit>

    /**
     * 启用或停用服务器。
     *
     * 标识不存在时不改变任何状态，返回失败。
     *
     * @param serverId 服务器标识
     * @param enabled 是否启用
     * @return 更新结果
     * @author Joker.X
     */
    suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit>

    /**
     * 重新读取持久化配置。
     *
     * 用于首次读取失败后的重试，以及外部清理存储后恢复内存状态。
     *
     * @return 读取结果，成功时携带读取到的服务器列表
     * @author Joker.X
     */
    suspend fun reload(): Result<List<McpServerConfig>>
}
