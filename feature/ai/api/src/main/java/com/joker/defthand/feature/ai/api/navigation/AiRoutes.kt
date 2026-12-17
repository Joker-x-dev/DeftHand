package com.joker.defthand.feature.ai.api.navigation

import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import kotlinx.serialization.Serializable

/**
 * AI 模块路由。
 *
 * @author Joker.X
 */
object AiRoutes {

    /**
     * 模型管理页路由，承载本地模型与云端模型两个标签页。
     *
     * @author Joker.X
     */
    @Serializable
    data object Models : NavKey

    /**
     * 模型在线下载页路由，展示后端模型库并承载下载进度。
     *
     * @author Joker.X
     */
    @Serializable
    data object ModelDownload : NavKey

    /**
     * 供应商配置表单页路由。
     *
     * 同一路由承载新增与编辑：给定 [configId] 时编辑已保存配置，仅给定 [providerId] 时按服务商目录
     * 预填新配置；两者都为空表示从自定义配置新建。
     *
     * @property configId 待编辑配置标识，空字符串表示新增
     * @property providerId 新增时用于预填的服务商标识，空字符串表示自定义配置
     * @author Joker.X
     */
    @Serializable
    data class ProviderEditor(
        val configId: String = "",
        val providerId: String = "",
    ) : NavKey

    /**
     * AI 设置页路由。
     *
     * @author Joker.X
     */
    @Serializable
    data object Settings : NavKey

    /**
     * 灵动岛设置页路由。
     *
     * @author Joker.X
     */
    @Serializable
    data object Island : NavKey

    /**
     * 记忆管理页路由，按作用域展示与编辑 Agent 长期记忆。
     *
     * @author Joker.X
     */
    @Serializable
    data object Memory : NavKey

    /**
     * 语音输入设置页路由。
     *
     * 承载语音识别服务、连接参数、识别语言与输入相关开关。
     *
     * @author Joker.X
     */
    @Serializable
    data object SpeechInput : NavKey

    /**
     * 语音朗读设置页路由。
     *
     * 承载播报服务、音色、语速、试听与自动朗读范围。
     *
     * @author Joker.X
     */
    @Serializable
    data object SpeechOutput : NavKey

    /**
     * 会话标题设置页路由。
     *
     * @author Joker.X
     */
    @Serializable
    data object ConversationTitle : NavKey

    /**
     * 工具列表页路由。
     *
     * 按工具目录分区展示全部已发布工具，支持整组与单项开关。
     *
     * @author Joker.X
     */
    @Serializable
    data object Tools : NavKey

    /**
     * MCP 服务器页路由。
     *
     * 承载外部 MCP 服务器的增删改查、启停、连接测试与工具发现结果。
     *
     * @author Joker.X
     */
    @Serializable
    data object McpServers : NavKey

    /**
     * 本地 MCP 服务设置页路由。
     *
     * 承载服务启停、连接地址、访问令牌、开放分级、安全开关与调用记录入口。
     *
     * @author Joker.X
     */
    @Serializable
    data object McpServerHost : NavKey

    /**
     * 本地 MCP 服务调用记录页路由。
     *
     * 展示最近 24 小时内的工具调用名称、客户端、结果与耗时。
     *
     * @author Joker.X
     */
    @Serializable
    data object McpServerCalls : NavKey

    /**
     * 技能列表页路由。
     *
     * 展示内置与已安装技能，支持启停、查看说明、从 GitHub 安装与卸载。
     *
     * @author Joker.X
     */
    @Serializable
    data object Skills : NavKey

    /**
     * 子代理档案页路由。
     *
     * 承载内置与自定义子代理档案的展示、启停、新增、编辑与删除。
     *
     * @author Joker.X
     */
    @Serializable
    data object Subagents : NavKey

    /**
     * 网页工具设置页路由。
     *
     * 承载搜索后端地址与凭据、抓取超时、正文上限与浏览器页面拉起开关。
     *
     * @author Joker.X
     */
    @Serializable
    data object WebTools : NavKey

    /**
     * 共享 Agent 浏览器页路由。
     *
     * 承载地址栏与共享 WebView 页面。页面按 [sessionKey] 取对应会话：Agent 运行时传入当前对话标识，
     * 侧边栏与设置页传入 [AiBrowserSessionKeys.MANUAL]，两类入口不会看到彼此的页面。
     *
     * @property sessionKey 浏览器会话键，默认手动浏览会话
     * @author Joker.X
     */
    @Serializable
    data class Browser(
        val sessionKey: String = AiBrowserSessionKeys.MANUAL,
    ) : NavKey

    /**
     * 当前对话调试页路由。
     *
     * 展示当前会话的全部消息行与本次应用运行的原始请求、响应和工具调用记录。
     *
     * @author Joker.X
     */
    @Serializable
    data object Debug : NavKey
}
