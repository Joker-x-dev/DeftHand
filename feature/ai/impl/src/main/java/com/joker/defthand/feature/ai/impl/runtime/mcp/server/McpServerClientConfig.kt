package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 本地 MCP 服务客户端配置文本的构造与展示规则。
 *
 * 纯函数实现，供设置页生成可复制的 JSON 配置、Claude Code 命令与连接地址，并支持单元测试。
 *
 * @author Joker.X
 */
internal object McpServerClientConfig {

    /** 调用记录保留时长：24 小时。 */
    const val CALLS_WINDOW_MS: Long = 24L * 60 * 60 * 1000

    /** 内存中最多保留的调用记录条数。 */
    const val MAX_CALL_RECORDS: Int = 200

    /** 客户端配置中的服务器键名。 */
    const val CLIENT_SERVER_KEY = "defthand"

    /** 格式化输出 JSON 使用的实例。 */
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    /**
     * 校验用户输入的端口文本。
     *
     * @param input 输入文本
     * @return 合法端口，不在 1024 至 65535 时为 null
     */
    fun parsePort(input: String): Int? = input.trim().toIntOrNull()?.takeIf { it in 1024..65535 }

    /**
     * 构造设置页展示与复制的连接地址列表。
     *
     * 开启局域网时优先列出可用的局域网地址，本机回环地址始终保留在末尾。
     *
     * @param lanEnabled 是否开启局域网访问
     * @param lanAddresses 当前可用的局域网 IPv4 地址
     * @param port 实际监听端口
     * @return 连接地址列表，首项为主地址
     */
    fun endpointUrls(lanEnabled: Boolean, lanAddresses: List<String>, port: Int): List<String> = buildList {
        if (lanEnabled) lanAddresses.forEach { add("http://$it:$port/mcp") }
        add("http://127.0.0.1:$port/mcp")
    }

    /**
     * 构造客户端可导入的 JSON 配置。
     *
     * @param url 服务端点地址
     * @param token 访问令牌
     * @return 两空格缩进的 JSON 文本
     */
    fun jsonConfig(url: String, token: String): String {
        val config = buildJsonObject {
            put(
                "mcpServers",
                buildJsonObject {
                    put(
                        CLIENT_SERVER_KEY,
                        buildJsonObject {
                            put("type", "http")
                            put("url", url)
                            put("headers", buildJsonObject { put("Authorization", "Bearer $token") })
                        },
                    )
                },
            )
        }
        return prettyJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    /**
     * 构造 Claude Code 添加 HTTP MCP 服务器的命令。
     *
     * @param url 服务端点地址
     * @param token 访问令牌
     * @return 可直接执行的命令行文本
     */
    fun claudeCodeCommand(url: String, token: String): String =
        "claude mcp add --transport http $CLIENT_SERVER_KEY $url --header \"Authorization: Bearer $token\""

    /**
     * 过滤最近 24 小时内的调用记录。
     *
     * @param records 按时间倒序保存的调用记录
     * @param nowMs 当前时间毫秒数
     * @return 保留在时间窗口内的记录
     */
    fun recentCalls(records: List<McpServerCallRecord>, nowMs: Long): List<McpServerCallRecord> {
        val since = nowMs - CALLS_WINDOW_MS
        return records.filter { it.atEpochMs >= since }
    }
}
