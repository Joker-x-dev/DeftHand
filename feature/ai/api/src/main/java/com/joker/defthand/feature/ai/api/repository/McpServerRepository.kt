package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import kotlinx.coroutines.flow.StateFlow

/**
 * MCP 服务器配置仓库契约。
 *
 * 向 MCP 服务器页、详情页与运行期提供唯一的配置来源：页面只订阅 [servers] 并调用更新方法，不直接
 * 读取键值存储；连接管理按配置的启用状态、认证方式与地址决定连接、刷新与断开。
 *
 * 认证凭据与配置分离开保存：配置只记录认证方式，令牌与 OAuth 凭据通过本仓库的凭据方法读写安全存储；
 * 切换认证方式或写入新凭据时清理不再使用的旧凭据，并清空工具发现的协议版本与过期时间，
 * 由下一次刷新重新协商。新增、更新、删除与启停都先持久化、成功后再更新内存状态，失败返回 [Result]。
 *
 * @author Joker.X
 */
interface McpServerRepository {

    /**
     * 已保存的服务器列表。
     *
     * 初始值为空集合；读取完成后切换为已保存内容，按 [McpServerConfig.sortOrder] 排列。
     */
    val servers: StateFlow<List<McpServerConfig>>

    /**
     * 新增服务器。
     *
     * 标识为空时由仓库分配，排序序号取当前最大值加一；标识已存在时原位替换，不产生重复条目。
     *
     * @param config 待保存的配置
     * @param bearerToken 认证方式为 Bearer 时保存的令牌
     * @param oauthCredential 认证方式为 OAuth 时保存的授权凭据
     * @return 保存结果，成功时携带分配标识与排序序号后的配置
     * @author Joker.X
     */
    suspend fun addServer(
        config: McpServerConfig,
        bearerToken: String = "",
        oauthCredential: McpOAuthCredential? = null,
    ): Result<McpServerConfig>

    /**
     * 更新已保存的服务器。
     *
     * 按 [McpServerConfig.id] 定位条目，标识不存在时失败。传入 [bearerToken] 或 [oauthCredential]
     * 或切换认证方式时同步更新安全存储并重置工具发现版本与过期时间。
     *
     * @param config 待保存的配置
     * @param bearerToken 非 null 时写入的新 Bearer 令牌
     * @param oauthCredential 非 null 时写入的新 OAuth 凭据
     * @return 保存结果，服务器不存在或持久化失败时失败
     * @author Joker.X
     */
    suspend fun updateServer(
        config: McpServerConfig,
        bearerToken: String? = null,
        oauthCredential: McpOAuthCredential? = null,
    ): Result<Unit>

    /**
     * 删除服务器并清除其全部凭据。
     *
     * @param serverId 服务器标识
     * @return 删除结果
     * @author Joker.X
     */
    suspend fun deleteServer(serverId: String): Result<Unit>

    /**
     * 启用或停用服务器。
     *
     * @param serverId 服务器标识
     * @param enabled 是否启用
     * @return 更新结果；标识不存在时失败
     * @author Joker.X
     */
    suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit>

    /**
     * 启用或停用单个远端工具。
     *
     * @param serverId 服务器标识
     * @param toolName 远端工具名
     * @param enabled 是否启用
     * @return 更新结果；服务器不存在时失败
     * @author Joker.X
     */
    suspend fun setToolEnabled(serverId: String, toolName: String, enabled: Boolean): Result<Unit>

    /**
     * 批量启用或停用一台服务器的全部工具。
     *
     * @param serverId 服务器标识
     * @param enabled 是否启用
     * @return 更新结果；服务器不存在时失败
     * @author Joker.X
     */
    suspend fun setAllToolsEnabled(serverId: String, enabled: Boolean): Result<Unit>

    /**
     * 批量启用或停用所有服务器的全部工具。
     *
     * @param enabled 是否启用
     * @return 更新结果
     * @author Joker.X
     */
    suspend fun setAllServersToolsEnabled(enabled: Boolean): Result<Unit>

    /**
     * 重新读取持久化配置。
     *
     * 用于首次读取失败后的重试，以及外部清理存储后恢复内存状态。
     *
     * @return 读取结果，成功时携带读取到的服务器列表
     * @author Joker.X
     */
    suspend fun reload(): Result<List<McpServerConfig>>

    /**
     * 读取服务器的 Bearer 令牌。
     *
     * @param serverId 服务器标识
     * @return 已保存的令牌，未保存时为 null
     * @author Joker.X
     */
    suspend fun bearerToken(serverId: String): String?

    /**
     * 读取服务器的 OAuth 凭据快照。
     *
     * @param serverId 服务器标识
     * @return 凭据快照，未保存或无法解密时为 null
     * @author Joker.X
     */
    suspend fun oauthCredential(serverId: String): McpOAuthCredential?

    /**
     * 保存 OAuth 凭据快照。
     *
     * @param serverId 服务器标识
     * @param credential 凭据快照
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun saveOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit>

    /**
     * 清除 OAuth 凭据快照。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun clearOAuthCredential(serverId: String): Result<Unit>
}
