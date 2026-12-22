package com.joker.defthand.feature.system.impl.pairing

/**
 * 从系统配对窗口文本中解析出的配对信息。
 *
 * @param code 6 位配对码，同窗口存在多个不同配对码时为空
 * @param port 配对端口，同窗口存在多个不同端口时为空
 * @author Joker.X
 */
internal data class PairingCodeReading(
    val code: String?,
    val port: Int?,
)

/**
 * 从系统配对窗口读取到、准备提交的配对尝试。
 *
 * @param code 6 位配对码
 * @param port 窗口上读到的端口，未读到时为空，由已发现的配对端口补齐
 * @author Joker.X
 */
internal data class PairingCodeAttempt(
    val code: String,
    val port: Int?,
)

/**
 * 系统无线调试配对窗口文本解析。
 *
 * 仅接受整段文本为 6 位数字的配对码，以及带合法端口的 IPv4 或 IPv6 地址；
 * 同一窗口出现多个不同取值时视为无法判定，避免误用其他数字。
 *
 * @author Joker.X
 */
internal object PairingCodeParser {

    /** 配对码匹配。 */
    private val CODE = Regex("""\d{6}""")

    /** IPv4 地址与端口匹配。 */
    private val IPV4_PORT = Regex(
        """(?<![\w.:])(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3}):(\d{1,5})(?![\w.:])""",
    )

    /** IPv6 地址与端口匹配。 */
    private val IPV6_PORT = Regex(
        """\[[0-9A-Fa-f]*:[0-9A-Fa-f:.]*(?:%[\w.]+)?]:(\d{1,5})(?![\w.:])""",
    )

    /**
     * 规范化用户输入的配对码。
     *
     * 去除所有非数字字符后必须恰好为 6 位。
     *
     * @param raw 原始输入
     * @return 规范化后的 6 位配对码，非法时返回 null
     * @author Joker.X
     */
    fun normalizeCode(raw: String): String? =
        raw.filter { it in '0'..'9' }.takeIf { it.length == 6 }

    /**
     * 从单个窗口的文本节点中解析配对码与端口。
     *
     * @param texts 窗口内全部文本节点
     * @return 解析结果
     * @author Joker.X
     */
    fun read(texts: List<String>): PairingCodeReading {
        val codes = texts.mapNotNull { text ->
            text.filterNot { it.isWhitespace() }.takeIf { CODE.matches(it) }
        }.toSet()
        val ports = texts.flatMap(::extractPorts).toSet()
        return PairingCodeReading(
            code = codes.singleOrNull(),
            port = ports.singleOrNull(),
        )
    }

    /**
     * 判断读到的配对码是否应该立即提交。
     *
     * 需要配对码非空、端口已知（窗口上读到或已发现配对服务）、该码未尝试过，
     * 且当前处于等待配对码阶段；配对中、连接中或已连接时不重复提交。
     *
     * @param reading 窗口解析结果
     * @param portFound 是否已发现配对服务端口
     * @param waiting 是否处于等待配对码状态
     * @param tried 已尝试过的配对码集合
     * @return 可提交的配对尝试，不满足条件时返回 null
     * @author Joker.X
     */
    fun attempt(
        reading: PairingCodeReading,
        portFound: Boolean,
        waiting: Boolean,
        tried: Set<String>,
    ): PairingCodeAttempt? {
        val code = reading.code ?: return null
        if (code in tried) return null
        if (reading.port == null && !portFound) return null
        return if (waiting) PairingCodeAttempt(code, reading.port) else null
    }

    /**
     * 提取文本中的合法 IPv4 或 IPv6 端口。
     *
     * @param text 待解析文本
     * @return 文本中出现的合法端口列表
     * @author Joker.X
     */
    private fun extractPorts(text: String): List<Int> {
        val ipv4Ports = IPV4_PORT.findAll(text).mapNotNull { match ->
            val octets = (1..4).map { index ->
                match.groupValues[index].toIntOrNull() ?: return@mapNotNull null
            }
            if (octets.any { it > 255 }) return@mapNotNull null
            match.groupValues[5].toIntOrNull()?.takeIf { it in 1..65535 }
        }
        val ipv6Ports = IPV6_PORT.findAll(text).mapNotNull { match ->
            match.groupValues[1].toIntOrNull()?.takeIf { it in 1..65535 }
        }
        return (ipv4Ports + ipv6Ports).toList()
    }
}
