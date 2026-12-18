package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.security.SecureRandom
import java.util.Base64

/**
 * 本地 MCP 服务访问令牌的生成规则。
 *
 * 令牌由 256 位安全随机数经 URL 安全 Base64（无填充）编码并带固定前缀，便于在配置中识别。
 *
 * @author Joker.X
 */
internal object McpServerTokens {

    /** 令牌字面前缀。 */
    private const val PREFIX = "dh_"

    /** 随机字节数。 */
    private const val TOKEN_BYTES = 32

    /**
     * 生成一个新令牌。
     *
     * @param random 安全随机源
     * @return 带前缀的访问令牌
     */
    fun generate(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
