package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * GitHub 技能发现测试。
 *
 * 发现只读仓库目录树，必须把「地址写法」「分支解析」「空目录」「网络与频率限制」分别落到
 * 可区分的错误码；用例用回放式请求通道覆盖这些分支，不访问真实网络。
 *
 * @author Joker.X
 */
class SkillGitHubDiscoveryTest {

    /** 回放式请求通道。 */
    private val transport = FakeGitHubTransport()

    /** 被测发现器。 */
    private val discovery = SkillGitHubDiscovery(transport)

    /** owner/repo 写法被解析。 */
    @Test
    fun `解析简洁仓库地址`() {
        val location = discovery.parseLocation("acme/toolkit")
        assertEquals("acme", location?.owner)
        assertEquals("toolkit", location?.repository)
        assertNull(location?.ref)
        assertNull(location?.path)
    }

    /** GitHub 链接中的分支与目录被解析。 */
    @Test
    fun `解析链接中的分支与目录`() {
        val location = discovery.parseLocation("https://github.com/acme/toolkit/tree/main/skills")
        assertEquals("main", location?.ref)
        assertEquals("skills", location?.path)
    }

    /** blob 链接取其所在目录。 */
    @Test
    fun `解析文件链接所在目录`() {
        val location = discovery.parseLocation(
            "https://github.com/acme/toolkit/blob/main/skills/alpha/SKILL.md",
        )
        assertEquals("main", location?.ref)
        assertEquals("skills/alpha", location?.path)
    }

    /** 非法地址返回空。 */
    @Test
    fun `非法仓库地址返回空`() {
        assertNull(discovery.parseLocation(""))
        assertNull(discovery.parseLocation("acme"))
        assertNull(discovery.parseLocation("acme/../etc"))
    }

    /** 目录树中的 SKILL.md 被解析为候选技能。 */
    @Test
    fun `发现仓库技能清单`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(200, TREE_BODY)
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Success, "发现应成功：$result")
        assertEquals(
            listOf("skills/alpha", "skills/beta"),
            result.candidates.map { candidate -> candidate.relativePath },
        )
        assertEquals(listOf("alpha", "beta"), result.candidates.map { candidate -> candidate.id })
        assertEquals("acme/toolkit", result.repository)
        assertEquals("main", result.ref)
    }

    /** 链接内的目录收窄发现范围。 */
    @Test
    fun `目录收窄发现范围`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(200, TREE_BODY)
        val result = discovery.discover("https://github.com/acme/toolkit/tree/main/skills/beta")
        assertTrue(result is SkillDiscoveryResult.Success, "发现应成功：$result")
        assertEquals(listOf("skills/beta"), result.candidates.map { candidate -> candidate.relativePath })
    }

    /** 未指定分支时读取仓库默认分支。 */
    @Test
    fun `自动解析默认分支`() {
        transport.responses["/repos/acme/toolkit" + "/git/trees/trunk"] = SkillHttpResponse(200, TREE_BODY)
        transport.responses["/repos/acme/toolkit"] = SkillHttpResponse(
            200,
            "{\"default_branch\":\"trunk\"}",
        )
        val result = discovery.discover("acme/toolkit")
        assertTrue(result is SkillDiscoveryResult.Success, "发现应成功：$result")
        assertEquals("trunk", result.ref)
        assertTrue(transport.urls.any { url -> url.contains("/git/trees/trunk") })
    }

    /** 仓库不存在返回未找到。 */
    @Test
    fun `仓库不存在`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(404, "{}")
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Failure)
        assertEquals(SkillDiscoveryErrorCode.NOT_FOUND, result.error.code)
    }

    /** 频率限制返回独立错误码。 */
    @Test
    fun `触发频率限制`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(403, "{}")
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Failure)
        assertEquals(SkillDiscoveryErrorCode.RATE_LIMITED, result.error.code)
    }

    /** 仓库内没有技能返回空目录。 */
    @Test
    fun `仓库内没有技能`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(
            200,
            "{\"tree\":[{\"path\":\"README.md\"}]}",
        )
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Failure)
        assertEquals(SkillDiscoveryErrorCode.EMPTY_CATALOG, result.error.code)
    }

    /** 网络失败返回网络错误。 */
    @Test
    fun `网络失败`() {
        transport.failure = IOException("掉线")
        transport.responses["/git/trees/main"] = SkillHttpResponse(200, TREE_BODY)
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Failure)
        assertEquals(SkillDiscoveryErrorCode.NETWORK_ERROR, result.error.code)
    }

    /** 目录树无法解析返回响应错误。 */
    @Test
    fun `目录树无法解析`() {
        transport.responses["/git/trees/main"] = SkillHttpResponse(200, "不是 JSON")
        val result = discovery.discover("acme/toolkit", ref = "main")
        assertTrue(result is SkillDiscoveryResult.Failure)
        assertEquals(SkillDiscoveryErrorCode.INVALID_RESPONSE, result.error.code)
    }

    private companion object {

        /** 目录树响应。 */
        const val TREE_BODY =
            "{\"tree\":[" +
                "{\"path\":\"README.md\"}," +
                "{\"path\":\"skills/alpha/SKILL.md\"}," +
                "{\"path\":\"skills/beta/SKILL.md\"}," +
                "{\"path\":\"skills/beta/references/guide.md\"}" +
                "]}"
    }
}

/**
 * 回放式 GitHub 请求通道。
 *
 * 按地址片段匹配预置响应；匹配时优先使用更长的片段，避免仓库详情地址抢先命中目录树地址。
 *
 * @author Joker.X
 */
private class FakeGitHubTransport : SkillGitHubTransport {

    /** 地址片段到响应。 */
    val responses: MutableMap<String, SkillHttpResponse> = mutableMapOf()

    /** 非空时所有请求以该异常失败。 */
    var failure: Throwable? = null

    /** 收到的请求地址。 */
    val urls: MutableList<String> = mutableListOf()

    override fun get(url: String): Result<SkillHttpResponse> {
        urls += url
        failure?.let { error -> return Result.failure(error) }
        val match = responses.entries
            .sortedByDescending { entry -> entry.key.length }
            .firstOrNull { entry -> url.contains(entry.key) }
            ?: return Result.failure(IOException("没有预置响应：" + url))
        return Result.success(match.value)
    }
}
