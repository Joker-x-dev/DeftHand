package com.joker.defthand.feature.ai.impl.runtime.skill

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 从仓库引用解析出的定位信息。
 *
 * @param owner 仓库所有者
 * @param repository 仓库名
 * @param ref 分支、标签或提交；null 表示使用仓库默认分支
 * @param path 收窄发现范围的仓库内目录
 * @author Joker.X
 */
internal data class GitHubRepositoryLocation(
    val owner: String,
    val repository: String,
    val ref: String?,
    val path: String?,
) {

    /** 仓库标识。 */
    val slug: String
        get() = owner + "/" + repository
}

/**
 * 仓库内发现的技能候选。
 *
 * 发现阶段只读取目录树，不下载技能内容，因此候选只有标识与路径；
 * 展示名与说明在安装完成后由技能包自身的元数据提供。
 *
 * @param id 技能标识，取技能目录名
 * @param relativePath 技能目录在仓库内的相对路径，仓库根目录为空字符串
 * @author Joker.X
 */
internal data class SkillDiscoveryCandidate(
    val id: String,
    val relativePath: String,
)

/**
 * 技能发现失败原因。
 *
 * @author Joker.X
 */
internal enum class SkillDiscoveryErrorCode {

    /** 仓库引用无法解析。 */
    INVALID_REPOSITORY,

    /** 网络请求失败。 */
    NETWORK_ERROR,

    /** 仓库或分支不存在。 */
    NOT_FOUND,

    /** 触发 GitHub 接口频率限制或权限限制。 */
    RATE_LIMITED,

    /** 接口返回内容无法解析。 */
    INVALID_RESPONSE,

    /** 仓库内没有技能。 */
    EMPTY_CATALOG,
}

/**
 * 技能发现失败详情。
 *
 * @param code 失败原因
 * @param message 面向用户的说明
 * @author Joker.X
 */
internal data class SkillDiscoveryError(
    val code: SkillDiscoveryErrorCode,
    val message: String,
)

/**
 * 技能发现结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillDiscoveryResult {

    /**
     * 发现成功。
     *
     * @param repository 仓库标识
     * @param ref 实际使用的分支、标签或提交
     * @param candidates 可用技能候选
     * @author Joker.X
     */
    data class Success(
        val repository: String,
        val ref: String,
        val candidates: List<SkillDiscoveryCandidate>,
    ) : SkillDiscoveryResult

    /**
     * 发现失败。
     *
     * @param error 失败详情
     * @author Joker.X
     */
    data class Failure(val error: SkillDiscoveryError) : SkillDiscoveryResult
}

/**
 * 公开 GitHub 仓库的技能发现。
 *
 * 只读访问仓库目录树，按 SKILL.md 的位置推导可用技能；发现不等于安装，本类不写入任何文件，
 * 也不下载技能内容。仓库引用支持 owner/repo 与常见 GitHub URL 形式，
 * 网络失败、仓库不存在、频率限制与空目录分别返回可区分的错误码。
 *
 * @param transport GitHub 接口请求通道
 * @author Joker.X
 */
internal class SkillGitHubDiscovery(
    private val transport: SkillGitHubTransport,
) {

    /**
     * 发现仓库内可安装的技能。
     *
     * @param repository 仓库引用，支持 owner/repo 与 GitHub URL
     * @param ref 可选的分支、标签或提交
     * @param path 可选的仓库内目录，用于收窄发现范围
     * @return 发现结果
     * @author Joker.X
     */
    fun discover(
        repository: String,
        ref: String? = null,
        path: String? = null,
    ): SkillDiscoveryResult {
        val location = parseLocation(repository, ref, path)
            ?: return failure(
                SkillDiscoveryErrorCode.INVALID_REPOSITORY,
                "无法识别的仓库地址；请填写 owner/repo 或 GitHub 链接。",
            )
        val resolvedRef = location.ref ?: resolveDefaultBranch(location) ?: return failure(
            SkillDiscoveryErrorCode.INVALID_RESPONSE,
            "无法读取仓库默认分支。",
        )
        val treeUrl = API_BASE + "/repos/" + location.owner + "/" + location.repository +
            "/git/trees/" + resolvedRef + "?recursive=1"
        val response = transport.get(treeUrl).getOrElse {
            return failure(SkillDiscoveryErrorCode.NETWORK_ERROR, "访问 GitHub 失败：" + it.message)
        }
        httpFailure(response)?.let { error -> return SkillDiscoveryResult.Failure(error) }
        val candidates = parseCandidates(response.body, location)
            ?: return failure(
                SkillDiscoveryErrorCode.INVALID_RESPONSE,
                "GitHub 返回的目录树无法解析。",
            )
        if (candidates.isEmpty()) {
            return failure(SkillDiscoveryErrorCode.EMPTY_CATALOG, "仓库内没有找到 SKILL.md。")
        }
        return SkillDiscoveryResult.Success(
            repository = location.slug,
            ref = resolvedRef,
            candidates = candidates,
        )
    }

    /**
     * 解析仓库引用。
     *
     * 接受 owner/repo、https://github.com/owner/repo、带 tree 或 blob 段的链接，
     * 以及带 .git 后缀的克隆地址；显式传入的分支与目录优先于链接内的同名信息。
     *
     * @param repository 仓库引用
     * @param ref 显式指定的分支、标签或提交
     * @param path 显式指定的目录
     * @return 定位信息，无法解析时为 null
     * @author Joker.X
     */
    fun parseLocation(
        repository: String,
        ref: String? = null,
        path: String? = null,
    ): GitHubRepositoryLocation? {
        val raw = repository.trim()
        if (raw.isEmpty() || raw.length > MAX_REFERENCE_LENGTH) return null
        var segments = raw.removePrefix("https://").removePrefix("http://")
        if (segments.startsWith(GITHUB_HOST + "/")) {
            segments = segments.removePrefix(GITHUB_HOST + "/")
        }
        val parts = segments.split('/').filter { part -> part.isNotEmpty() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        if (!isSafeSegment(owner) || !isSafeSegment(repo)) return null
        var derivedRef: String? = null
        var derivedPath: String? = null
        val markerIndex = parts.indexOfFirst { part -> part == "tree" || part == "blob" }
        if (markerIndex in 0 until parts.size - 1) {
            derivedRef = parts[markerIndex + 1]
            if (parts.size > markerIndex + 2) {
                derivedPath = parts.drop(markerIndex + 2).joinToString("/")
            }
            // blob 链接指向具体文件，技能目录取其所在目录。
            if (parts[markerIndex] == "blob" && derivedPath != null) {
                derivedPath = derivedPath.substringBeforeLast('/', "")
            }
        }
        val mergedRef = ref?.trim()?.takeIf { value -> value.isNotEmpty() } ?: derivedRef
        val mergedPath = path?.trim()?.takeIf { value -> value.isNotEmpty() } ?: derivedPath
        if (mergedRef != null && !isSafeSegment(mergedRef)) return null
        val normalizedPath = mergedPath?.let { value ->
            val cleaned = value.removePrefix("/").removeSuffix("/")
            if (cleaned.isEmpty()) {
                null
            } else {
                SkillPathGuard.normalizeRelativePath(cleaned)
            }
        }
        if (mergedPath != null && normalizedPath == null) return null
        return GitHubRepositoryLocation(
            owner = owner,
            repository = repo,
            ref = mergedRef,
            path = normalizedPath,
        )
    }

    /**
     * 读取仓库默认分支。
     *
     * @param location 仓库定位信息
     * @return 默认分支，读取失败时为 null
     * @author Joker.X
     */
    private fun resolveDefaultBranch(location: GitHubRepositoryLocation): String? {
        val url = API_BASE + "/repos/" + location.owner + "/" + location.repository
        val response = transport.get(url).getOrNull() ?: return null
        if (response.code !in SUCCESS_RANGE) return null
        return runCatching {
            Json.parseToJsonElement(response.body)
                .jsonObject["default_branch"]
                ?.jsonPrimitive
                ?.content
        }.getOrNull()?.takeIf { branch -> branch.isNotBlank() }
    }

    /**
     * 从目录树响应中推导技能候选。
     *
     * @param body 目录树响应正文
     * @param location 仓库定位信息
     * @return 技能候选，响应无法解析时为 null
     * @author Joker.X
     */
    private fun parseCandidates(
        body: String,
        location: GitHubRepositoryLocation,
    ): List<SkillDiscoveryCandidate>? {
        val paths = runCatching {
            Json.parseToJsonElement(body)
                .jsonObject["tree"]
                ?.jsonArray
                ?.mapNotNull { element -> element.jsonObject["path"]?.jsonPrimitive?.content }
        }.getOrNull() ?: return null
        val scope = location.path
        return paths
            .filter { path -> scope == null || path == scope || path.startsWith(scope + "/") }
            .filter { path -> path == SkillPathGuard.SKILL_FILE || path.endsWith("/" + SkillPathGuard.SKILL_FILE) }
            .mapNotNull { path ->
                val parent = SkillArchiveValidation.parentPath(path)
                val id = SkillArchiveValidation.deriveSkillId(parent, location.repository)
                    ?: return@mapNotNull null
                SkillDiscoveryCandidate(id = id, relativePath = parent.orEmpty())
            }
            .distinctBy { candidate -> candidate.relativePath }
            .sortedBy { candidate -> candidate.relativePath }
    }

    /**
     * 把 HTTP 响应映射为发现失败。
     *
     * @param response HTTP 响应
     * @return 失败详情，响应成功时为 null
     * @author Joker.X
     */
    private fun httpFailure(response: SkillHttpResponse): SkillDiscoveryError? = when {
        response.code in SUCCESS_RANGE -> null
        response.code == HTTP_NOT_FOUND -> SkillDiscoveryError(
            SkillDiscoveryErrorCode.NOT_FOUND,
            "仓库或分支不存在，或该仓库不是公开仓库。",
        )

        response.code == HTTP_FORBIDDEN || response.code == HTTP_TOO_MANY_REQUESTS ->
            SkillDiscoveryError(
                SkillDiscoveryErrorCode.RATE_LIMITED,
                "GitHub 接口访问受限（频率限制），请稍后再试。",
            )

        response.code == HTTP_UNAUTHORIZED -> SkillDiscoveryError(
            SkillDiscoveryErrorCode.NOT_FOUND,
            "仓库不可访问，仅支持公开仓库。",
        )

        else -> SkillDiscoveryError(
            SkillDiscoveryErrorCode.NETWORK_ERROR,
            "GitHub 返回状态码 " + response.code + "。",
        )
    }

    /**
     * 判断路径段是否安全。
     *
     * @param segment 路径段
     * @return 安全时为 true
     * @author Joker.X
     */
    private fun isSafeSegment(segment: String): Boolean =
        segment.isNotEmpty() &&
            segment != "." &&
            segment != ".." &&
            segment.none { character ->
                character == '/' || character == '\\' || character.isISOControl()
            }

    /**
     * 构造发现失败结果。
     *
     * @param code 失败原因
     * @param message 面向用户的说明
     * @return 发现失败结果
     * @author Joker.X
     */
    private fun failure(code: SkillDiscoveryErrorCode, message: String): SkillDiscoveryResult =
        SkillDiscoveryResult.Failure(SkillDiscoveryError(code, message))

    private companion object {

        /** GitHub 站点域名。 */
        const val GITHUB_HOST = "github.com"

        /** GitHub 接口根地址。 */
        const val API_BASE = "https://api.github.com"

        /** 仓库引用最大长度。 */
        const val MAX_REFERENCE_LENGTH = 500

        /** 成功状态码区间。 */
        val SUCCESS_RANGE = 200..299

        /** 未找到。 */
        const val HTTP_NOT_FOUND = 404

        /** 未授权。 */
        const val HTTP_UNAUTHORIZED = 401

        /** 禁止访问，GitHub 用该状态码表达频率限制。 */
        const val HTTP_FORBIDDEN = 403

        /** 请求过多。 */
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
