package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 生图各渠道的接口地址拼接规则。
 *
 * 地址只按渠道协议与接口根地址生成，不承载密钥；凭据由请求头携带。
 *
 * @author Joker.X
 */
internal object ImageGenUrls {

    /** 官方 Vertex 接口主机。 */
    private const val OFFICIAL_VERTEX_HOST = "aiplatform.googleapis.com"

    /** 官方 Vertex 项目路径格式。 */
    private val vertexProjectPath = Regex("/v1(?:beta1)?/projects/([A-Za-z0-9_-]+)/locations/([a-z0-9-]+)")

    /**
     * 拼接接口路径。
     *
     * @param baseUrl 接口根地址
     * @param path 相对路径
     * @return 不含查询参数的完整地址
     * @author Joker.X
     */
    private fun appendPath(baseUrl: String, path: String): String =
        "${baseUrl.trim().trimEnd('/')}/${path.trimStart('/')}"

    /**
     * OpenAI 图片生成地址。
     *
     * @param baseUrl 接口根地址
     * @return 完整地址
     * @author Joker.X
     */
    fun openAiImagesGenerationsUrl(baseUrl: String): String = appendPath(baseUrl, "images/generations")

    /**
     * OpenAI 图片编辑地址。
     *
     * @param baseUrl 接口根地址
     * @return 完整地址
     * @author Joker.X
     */
    fun openAiImagesEditsUrl(baseUrl: String): String = appendPath(baseUrl, "images/edits")

    /**
     * 千问同步多模态生成地址。
     *
     * @param baseUrl 接口根地址
     * @return 完整地址
     * @author Joker.X
     */
    fun qwenMultimodalGenerationUrl(baseUrl: String): String =
        appendPath(baseUrl, "api/v1/services/aigc/multimodal-generation/generation")

    /**
     * Gemini Interactions 地址。
     *
     * @param baseUrl 接口根地址
     * @return 完整地址
     * @author Joker.X
     */
    fun geminiInteractionsUrl(baseUrl: String): String = appendPath(baseUrl, "interactions")

    /**
     * 判断地址是否指向官方 Vertex 接口主机。
     *
     * @param baseUrl 接口地址
     * @return 官方主机时为 true
     * @author Joker.X
     */
    fun isOfficialVertexBaseUrl(baseUrl: String): Boolean {
        val host = baseUrl.trim().toHttpUrlOrNull()?.host ?: return false
        return host == OFFICIAL_VERTEX_HOST ||
            host.endsWith("-$OFFICIAL_VERTEX_HOST") ||
            host == "aiplatform.us.rep.googleapis.com" ||
            host == "aiplatform.eu.rep.googleapis.com"
    }

    /**
     * 解析 Vertex AI 生图地址。
     *
     * 无项目标识且使用官方地址时为 Express 模式，固定走全局主机与无项目路径。
     *
     * @param config 运行时配置
     * @return generateContent 完整地址
     * @author Joker.X
     */
    fun resolveVertexImageUrl(config: ImageGenRuntimeConfig): String {
        val project = config.vertexProject.trim()
        val baseUrl = if (project.isEmpty() && isOfficialVertexBaseUrl(config.baseUrl)) {
            "https://aiplatform.googleapis.com/v1beta1"
        } else {
            config.baseUrl.trim()
        }
        val normalizedBase = baseUrl.trimEnd('/')
        val model = config.model.trim()
            .removePrefix("models/")
            .removePrefix("publishers/google/models/")
            .trim('/')
        val location = config.vertexLocation.trim().lowercase().ifBlank { "global" }
        val parsed = normalizedBase.toHttpUrlOrNull()
        val scoped = parsed?.encodedPath?.let { vertexProjectPath.find(it) }
        val projectId = scoped?.groupValues?.getOrNull(1) ?: project
        val resolvedLocation = scoped?.groupValues?.getOrNull(2) ?: location
        var resolvedBase = normalizedBase
        val host = parsed?.host.orEmpty()
        val isOfficial = host == OFFICIAL_VERTEX_HOST ||
            host.endsWith("-$OFFICIAL_VERTEX_HOST") ||
            host in setOf("aiplatform.us.rep.googleapis.com", "aiplatform.eu.rep.googleapis.com")
        if (projectId.isNotEmpty() && parsed != null && isOfficial) {
            val targetHost = when (resolvedLocation) {
                "global" -> OFFICIAL_VERTEX_HOST
                "us", "eu" -> "aiplatform.$resolvedLocation.rep.googleapis.com"
                else -> "$resolvedLocation-$OFFICIAL_VERTEX_HOST"
            }
            if (host != targetHost) {
                resolvedBase = parsed.newBuilder().host(targetHost).build().toString().trimEnd('/')
            }
        }
        val hasProjectPath = resolvedBase.contains("/projects/", ignoreCase = true)
        val path = if (projectId.isNotEmpty() && !hasProjectPath) {
            "projects/$projectId/locations/$resolvedLocation/publishers/google/models/$model"
        } else {
            "publishers/google/models/$model"
        }
        return appendPath(resolvedBase, path) + ":generateContent"
    }
}
