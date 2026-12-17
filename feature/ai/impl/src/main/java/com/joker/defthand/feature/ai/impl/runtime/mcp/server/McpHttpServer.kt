package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 本地 MCP 服务收到的一次 HTTP 请求。
 *
 * 头名统一为小写，同名头只保留第一个值；目标保持请求行原文，路径通过 [path] 读取。
 *
 * @author Joker.X
 */
internal class McpHttpRequest(
    /** 请求方法，保持原始大小写。 */
    val method: String,
    /** 请求目标，可能包含查询串。 */
    val target: String,
    /** 已完成小写归一化的请求头。 */
    val headers: Map<String, String>,
    /** 原始请求体字节。 */
    val body: ByteArray,
    /** 对端地址，用于来源校验与失败限速。 */
    val remoteAddress: InetAddress,
) {

    /** 去掉查询串后的请求路径。 */
    val path: String get() = target.substringBefore('?')

    /**
     * 按名称读取请求头。
     *
     * @param name 头名称，大小写不敏感
     * @return 请求头取值，缺失时为 null
     */
    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]
}

/**
 * 本地 MCP 服务返回的一次 HTTP 响应。
 *
 * @author Joker.X
 */
internal class McpHttpResponse(
    /** HTTP 状态码。 */
    val status: Int,
    /** 响应正文，默认按 UTF-8 JSON 输出。 */
    val body: String = "",
    /** 响应内容类型，空正文时为 null。 */
    val contentType: String? = if (body.isEmpty()) null else "application/json",
    /** 附加响应头，例如会话标识与重试等待时间。 */
    val headers: Map<String, String> = emptyMap(),
)

/**
 * 本地 MCP 服务的最小 HTTP/1.1 监听器。
 *
 * 只服务单一 MCP 端点：支持 keep-alive、Content-Length 与 chunked 请求体，响应一次性写出，
 * 不提供 SSE 流。实现只依赖标准库，可在 JVM 单测中以真实本地 socket 驱动。
 *
 * @param bindAddress 监听地址，仅本机或全部网卡
 * @param port 首选端口，0 表示由系统分配
 * @param handler 请求处理入口
 * @param maxConnections 允许并发服务的连接上限
 * @param idleTimeoutMs 连接空闲超时毫秒数
 * @author Joker.X
 */
internal class McpHttpServer(
    bindAddress: InetAddress,
    port: Int,
    private val handler: (McpHttpRequest) -> McpHttpResponse,
    private val maxConnections: Int = 16,
    private val idleTimeoutMs: Int = 60_000,
) : AutoCloseable {

    /** 已绑定端口的服务端套接字。 */
    private val serverSocket = ServerSocket().apply {
        reuseAddress = true
        bind(InetSocketAddress(bindAddress, port), BACKLOG)
    }

    /** 关闭标记，保证重复关闭只释放一次资源。 */
    private val closed = AtomicBoolean(false)

    /** 工作线程序号。 */
    private val threadIds = AtomicInteger()

    /** 当前打开的连接集合，关闭时统一中断。 */
    private val openSockets = ConcurrentHashMap.newKeySet<Socket>()

    /** 处理连接的并发工作池。 */
    private val workers = ThreadPoolExecutor(
        0, maxConnections, 30L, TimeUnit.SECONDS, SynchronousQueue<Runnable>(),
    ) { runnable -> Thread(runnable, "defthand-mcp-http-" + threadIds.incrementAndGet()).apply { isDaemon = true } }

    /** 接收连接的守护线程。 */
    private val acceptThread = Thread(::acceptLoop, "defthand-mcp-accept").apply { isDaemon = true }

    /** 实际监听的端口，首选端口被占用时由系统分配。 */
    val port: Int get() = serverSocket.localPort

    /**
     * 启动接收线程。
     *
     * @return 当前监听器
     */
    fun start(): McpHttpServer {
        acceptThread.start()
        return this
    }

    /** 关闭监听与全部活动连接。 */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { serverSocket.close() }
        openSockets.forEach { runCatching { it.close() } }
        workers.shutdownNow()
    }

    /** 循环接收连接并交给工作池处理。 */
    private fun acceptLoop() {
        while (!closed.get()) {
            val socket = try {
                serverSocket.accept()
            } catch (_: IOException) {
                if (closed.get()) return else continue
            }
            try {
                workers.execute { serve(socket) }
            } catch (_: RejectedExecutionException) {
                runCatching {
                    socket.soTimeout = 2_000
                    writeResponse(socket.getOutputStream(), McpHttpResponse(503), keepAlive = false)
                }
                runCatching { socket.close() }
            }
        }
    }

    /**
     * 在单个连接上按请求顺序处理请求。
     *
     * @param socket 已接受的客户端连接
     */
    private fun serve(socket: Socket) {
        openSockets += socket
        try {
            socket.soTimeout = idleTimeoutMs
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            while (!closed.get()) {
                val parsed = try {
                    readRequest(input, socket.inetAddress) ?: return
                } catch (failure: HttpParseException) {
                    writeResponse(output, McpHttpResponse(failure.status), keepAlive = false)
                    return
                }
                val response = runCatching { handler(parsed.request) }
                    .getOrElse { McpHttpResponse(500) }
                writeResponse(output, response, parsed.keepAlive)
                if (!parsed.keepAlive) return
            }
        } catch (_: IOException) {
            // 超时或对端断开：关闭连接即可
        } finally {
            openSockets -= socket
            runCatching { socket.close() }
        }
    }

    /** 已解析的请求与连接复用决定。 */
    private class ParsedRequest(
        /** 解析后的请求。 */
        val request: McpHttpRequest,
        /** 是否保持连接。 */
        val keepAlive: Boolean,
    )

    /** 请求解析失败，携带对应 HTTP 状态码。 */
    private class HttpParseException(
        /** 应返回的 HTTP 状态码。 */
        val status: Int,
    ) : IOException()

    /**
     * 读取并解析一个 HTTP 请求。
     *
     * @param input 连接输入流
     * @param remote 对端地址
     * @return 解析结果，连接在请求前正常关闭时为 null
     */
    private fun readRequest(input: InputStream, remote: InetAddress): ParsedRequest? {
        val requestLine = readLine(input, allowEof = true) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) throw HttpParseException(400)
        val headers = linkedMapOf<String, String>()
        var headerBytes = requestLine.length
        while (true) {
            val line = readLine(input, allowEof = false) ?: throw HttpParseException(400)
            if (line.isEmpty()) break
            headerBytes += line.length
            if (headerBytes > MAX_HEADER_BYTES) throw HttpParseException(431)
            val separator = line.indexOf(':')
            if (separator <= 0) throw HttpParseException(400)
            val name = line.substring(0, separator).trim().lowercase(Locale.ROOT)
            // 同名请求头只保留第一次出现的取值，避免冲突值绕过校验
            headers.putIfAbsent(name, line.substring(separator + 1).trim())
        }
        val body = when {
            headers["transfer-encoding"]?.lowercase(Locale.ROOT)?.contains("chunked") == true -> readChunked(input)
            headers["content-length"] != null -> {
                val length = headers.getValue("content-length").toLongOrNull()
                    ?: throw HttpParseException(400)
                if (length < 0) throw HttpParseException(400)
                if (length > MAX_BODY_BYTES) throw HttpParseException(413)
                readExactly(input, length.toInt())
            }
            else -> ByteArray(0)
        }
        val version = parts[2]
        val connection = headers["connection"]?.lowercase(Locale.ROOT).orEmpty()
        val keepAlive = if (version == "HTTP/1.0") connection.contains("keep-alive") else !connection.contains("close")
        return ParsedRequest(McpHttpRequest(parts[0], parts[1], headers, body, remote), keepAlive)
    }

    /**
     * 读取 chunked 编码的请求体。
     *
     * @param input 连接输入流
     * @return 解码后的请求体字节
     */
    private fun readChunked(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLine(input, allowEof = false) ?: throw HttpParseException(400)
            val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: throw HttpParseException(400)
            if (size < 0) throw HttpParseException(400)
            if (size == 0) {
                while (true) {
                    val trailer = readLine(input, allowEof = false) ?: throw HttpParseException(400)
                    if (trailer.isEmpty()) return output.toByteArray()
                }
            }
            if (output.size() + size > MAX_BODY_BYTES) throw HttpParseException(413)
            output.write(readExactly(input, size))
            if (readLine(input, allowEof = false) != "") throw HttpParseException(400)
        }
    }

    /**
     * 按声明长度读取定长字节。
     *
     * @param input 连接输入流
     * @param length 字节数
     * @return 读取到的字节
     */
    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read < 0) throw HttpParseException(400)
            offset += read
        }
        return buffer
    }

    /**
     * 按 CRLF（容忍裸 LF）读取一行 ISO-8859-1 文本。
     *
     * @param input 连接输入流
     * @param allowEof 首字节即结束流时是否允许返回 null
     * @return 行内容，允许的流结束返回 null
     */
    private fun readLine(input: InputStream, allowEof: Boolean): String? {
        val line = StringBuilder()
        while (true) {
            val value = input.read()
            if (value < 0) {
                if (line.isEmpty() && allowEof) return null
                throw HttpParseException(400)
            }
            if (value == '\n'.code) {
                if (line.isNotEmpty() && line.last() == '\r') line.setLength(line.length - 1)
                return line.toString()
            }
            line.append(value.toChar())
            if (line.length > MAX_HEADER_BYTES) throw HttpParseException(431)
        }
    }

    /**
     * 一次性写出完整响应。
     *
     * @param output 连接输出流
     * @param response 响应内容
     * @param keepAlive 是否保持连接
     */
    private fun writeResponse(output: OutputStream, response: McpHttpResponse, keepAlive: Boolean) {
        val body = response.body.toByteArray(Charsets.UTF_8)
        val head = StringBuilder()
            .append("HTTP/1.1 ").append(response.status).append(' ').append(reason(response.status)).append("\r\n")
            .append("Content-Length: ").append(body.size).append("\r\n")
            .append("Connection: ").append(if (keepAlive) "keep-alive" else "close").append("\r\n")
            .append("Cache-Control: no-store\r\n")
        response.contentType?.let { head.append("Content-Type: ").append(it).append("\r\n") }
        response.headers.forEach { (name, value) -> head.append(name).append(": ").append(value).append("\r\n") }
        head.append("\r\n")
        output.write(head.toString().toByteArray(Charsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    /**
     * 把状态码映射为响应行原因短语。
     *
     * @param status HTTP 状态码
     * @return 原因短语
     */
    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        202 -> "Accepted"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        413 -> "Payload Too Large"
        429 -> "Too Many Requests"
        431 -> "Request Header Fields Too Large"
        503 -> "Service Unavailable"
        else -> "Internal Server Error"
    }

    private companion object {
        /** 监听队列长度。 */
        const val BACKLOG = 32
        /** 请求行与请求头累计字节上限。 */
        const val MAX_HEADER_BYTES = 16 * 1024
        /** 请求体字节上限。 */
        const val MAX_BODY_BYTES = 1024 * 1024
    }
}
