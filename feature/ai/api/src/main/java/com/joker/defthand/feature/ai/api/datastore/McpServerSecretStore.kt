package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential

/**
 * MCP 凭据安全存储契约。
 *
 * Bearer 令牌与 OAuth 凭据与普通配置分离保存，接口位于 api 层供仓库与运行期协调器使用；
 * 实现方必须使用 Android Keystore 的 AES/GCM 密文存储，不把明文令牌写入普通配置。
 * 所有操作失败以 [Result] 返回，不向调用方抛裸异常；任何日志与异常都不得包含凭据正文。
 *
 * @author Joker.X
 */
interface McpServerSecretStore {

    /**
     * 读取服务器的 Bearer 令牌。
     *
     * @param serverId 服务器标识
     * @return 解密后的令牌，未保存或密文无法解密时为 null
     * @author Joker.X
     */
    suspend fun readBearerToken(serverId: String): String?

    /**
     * 保存 Bearer 令牌，空白令牌等价于清除。
     *
     * @param serverId 服务器标识
     * @param token 令牌正文
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun writeBearerToken(serverId: String, token: String): Result<Unit>

    /**
     * 清除 Bearer 令牌。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun removeBearerToken(serverId: String): Result<Unit>

    /**
     * 读取 OAuth 凭据快照。
     *
     * @param serverId 服务器标识
     * @return 解密并解码后的凭据，未保存或无法解密时为 null
     * @author Joker.X
     */
    suspend fun readOAuthCredential(serverId: String): McpOAuthCredential?

    /**
     * 保存 OAuth 凭据快照。
     *
     * @param serverId 服务器标识
     * @param credential 凭据快照
     * @return 保存结果
     * @author Joker.X
     */
    suspend fun writeOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit>

    /**
     * 清除 OAuth 凭据。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun removeOAuthCredential(serverId: String): Result<Unit>

    /**
     * 清除服务器的全部凭据。
     *
     * @param serverId 服务器标识
     * @return 清除结果
     * @author Joker.X
     */
    suspend fun clear(serverId: String): Result<Unit>
}
