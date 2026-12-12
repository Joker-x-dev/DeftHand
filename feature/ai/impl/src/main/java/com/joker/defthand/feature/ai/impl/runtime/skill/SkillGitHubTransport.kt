package com.joker.defthand.feature.ai.impl.runtime.skill

import com.joker.defthand.core.network.annotation.ExternalApi
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * GitHub 接口响应。
 *
 * 只保留状态码与正文：发现流程需要按状态码区分仓库不存在与频率限制，
 * 正文由调用方按 JSON 解析，避免在通道层引入接口模型。
 *
 * @param code HTTP 状态码
 * @param body 响应正文
 * @author Joker.X
 */
internal data class SkillHttpResponse(
    val code: Int,
    val body: String,
)

/**
 * GitHub 只读请求通道。
 *
 * 抽象成接口后，发现逻辑可以在单元测试中回放固定响应，不访问真实网络。
 *
 * @author Joker.X
 */
internal interface SkillGitHubTransport {

    /**
     * 发起一次 GET 请求。
     *
     * @param url 完整地址
     * @return 响应，网络失败时为失败的 Result
     * @author Joker.X
     */
    fun get(url: String): Result<SkillHttpResponse>
}

/**
 * 技能压缩包下载通道。
 *
 * 与发现分开：发现只读目录树，安装时才下载压缩包，失败原因与体积约束也不同。
 *
 * @author Joker.X
 */
internal interface SkillArchiveDownloader {

    /**
     * 下载仓库压缩包。
     *
     * @param owner 仓库所有者
     * @param repository 仓库名
     * @param ref 分支、标签或提交
     * @param destination 目标文件
     * @return 下载结果
     * @author Joker.X
     */
    fun download(
        owner: String,
        repository: String,
        ref: String,
        destination: File,
    ): Result<Unit>
}

/**
 * 基于 OkHttp 的 GitHub 通道。
 *
 * 复用外部端点共享客户端以共享连接池，同时关闭重试：技能发现与下载都是一次性只读请求，
 * 重复请求只会加重外部接口的调用配额消耗。下载按压缩包体积上限逐块写入，超限即中止。
 *
 * @param baseClient 外部端点共享客户端
 * @author Joker.X
 */
internal class OkHttpSkillGitHubTransport @Inject constructor(
    @ExternalApi baseClient: OkHttpClient,
) : SkillGitHubTransport, SkillArchiveDownloader {

    /** 技能请求客户端。 */
    private val client: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /**
     * 发起一次 GET 请求。
     *
     * @param url 完整地址
     * @return 响应
     * @author Joker.X
     */
    override fun get(url: String): Result<SkillHttpResponse> = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Accept", ACCEPT_HEADER)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            SkillHttpResponse(code = response.code, body = response.body.string())
        }
    }

    /**
     * 下载仓库压缩包。
     *
     * @param owner 仓库所有者
     * @param repository 仓库名
     * @param ref 分支、标签或提交
     * @param destination 目标文件
     * @return 下载结果
     * @author Joker.X
     */
    override fun download(
        owner: String,
        repository: String,
        ref: String,
        destination: File,
    ): Result<Unit> = runCatching {
        val url = ARCHIVE_BASE + "/" + owner + "/" + repository + "/zip/" + ref
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("下载技能包失败，状态码 " + response.code)
            }
            destination.parentFile?.mkdirs()
            response.body.byteStream().use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > SkillArchiveValidation.MAX_ARCHIVE_BYTES) {
                            throw IOException("技能包超过体积上限")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    private companion object {

        /** GitHub 压缩包下载地址前缀。 */
        const val ARCHIVE_BASE = "https://codeload.github.com"

        /** 请求接受类型。 */
        const val ACCEPT_HEADER = "application/vnd.github+json"

        /** GitHub 接口要求的客户端标识。 */
        const val USER_AGENT = "DeftHand-SkillDiscovery"

        /** 连接超时秒数。 */
        const val CONNECT_TIMEOUT_SECONDS = 15L

        /** 读取超时秒数。 */
        const val READ_TIMEOUT_SECONDS = 30L

        /** 下载缓冲大小。 */
        const val BUFFER_BYTES = 16 * 1024
    }
}
