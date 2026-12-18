package com.joker.defthand.feature.ai.api.navigation

import com.joker.defthand.core.navigation.navigate
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys

/**
 * AI 功能域导航入口。
 *
 * @author Joker.X
 */
object AiNavigator {

    /**
     * 打开归档会话的宿主回调。
     *
     * 由装配层在应用启动时注册：把目标会话设为当前对话并返回主聊天界面。
     * 未注册时只切换当前会话，不改变页面栈。
     */
    @Volatile
    var archivedConversationOpener: ((String) -> Unit)? = null

    /**
     * 打开定时任务归档会话。
     *
     * @param conversationKey 归档会话标识
     */
    fun openArchivedConversation(conversationKey: String) {
        val opener = archivedConversationOpener
        if (opener != null) {
            opener(conversationKey)
        } else {
            com.joker.defthand.feature.ai.api.state.AiConversationState.selectConversation(conversationKey)
        }
    }

    /**
     * 打开本地模型管理页。
     *
     * @author Joker.X
     */
    fun toModels() = navigate(AiRoutes.Models)

    /**
     * 打开模型在线下载页。
     *
     * @author Joker.X
     */
    fun toModelDownload() = navigate(AiRoutes.ModelDownload)

    /**
     * 打开供应商配置表单页。
     *
     * @param configId 待编辑配置标识，空字符串表示新增
     * @param providerId 新增时用于预填的服务商标识，空字符串表示自定义配置
     * @author Joker.X
     */
    fun toProviderEditor(configId: String = "", providerId: String = "") =
        navigate(AiRoutes.ProviderEditor(configId = configId, providerId = providerId))

    /**
     * 打开供应商模型管理页。
     *
     * @param configId 所属供应商连接标识
     */
    fun toProviderModels(configId: String) = navigate(AiRoutes.ProviderModels(configId = configId))

    /**
     * 打开模型编辑页。
     *
     * @param configId 所属供应商连接标识
     * @param modelKey 待编辑模型条目标识，空字符串表示新增
     */
    fun toProviderModelEdit(configId: String, modelKey: String = "") =
        navigate(AiRoutes.ProviderModelEdit(configId = configId, modelKey = modelKey))

    /**
     * 打开 AI 设置页。
     *
     * @author Joker.X
     */
    fun toSettings() = navigate(AiRoutes.Settings)

    /**
     * 打开灵动岛设置页。
     *
     * @author Joker.X
     */
    fun toIsland() = navigate(AiRoutes.Island)

    /**
     * 打开记忆管理页。
     *
     * @author Joker.X
     */
    fun toMemory() = navigate(AiRoutes.Memory)

    /**
     * 打开语音输入设置页。
     *
     * @author Joker.X
     */
    fun toSpeechInputSettings() = navigate(AiRoutes.SpeechInput)

    /**
     * 打开语音朗读设置页。
     *
     * @author Joker.X
     */
    fun toSpeechOutputSettings() = navigate(AiRoutes.SpeechOutput)

    /**
     * 打开千问文件转写的 OSS 临时存储配置页。
     *
     * @author Joker.X
     */
    fun toSpeechOssSettings() = navigate(AiRoutes.SpeechOss)

    /**
     * 打开会话标题设置页。
     *
     * @author Joker.X
     */
    fun toConversationTitleSettings() = navigate(AiRoutes.ConversationTitle)

    /**
     * 打开工具列表页。
     *
     * @author Joker.X
     */
    fun toTools() = navigate(AiRoutes.Tools)

    /**
     * 打开 MCP 服务器页。
     *
     * @author Joker.X
     */
    fun toMcpServers() = navigate(AiRoutes.McpServers)

    /**
     * 打开本地 MCP 服务设置页。
     *
     * @author Joker.X
     */
    fun toMcpServerHost() = navigate(AiRoutes.McpServerHost)

    /**
     * 打开本地 MCP 服务调用记录页。
     *
     * @author Joker.X
     */
    fun toMcpServerCalls() = navigate(AiRoutes.McpServerCalls)

    /**
     * 打开技能列表页。
     *
     * @author Joker.X
     */
    fun toSkills() = navigate(AiRoutes.Skills)

    /**
     * 打开子智能体设置页。
     *
     * @author Joker.X
     */
    fun toSubagents() = navigate(AiRoutes.Subagents)

    /**
     * 打开网页工具设置页。
     *
     * @author Joker.X
     */
    fun toWebTools() = navigate(AiRoutes.WebTools)

    /**
     * 打开共享 Agent 浏览器页。
     *
     * @param sessionKey 浏览器会话键，默认手动浏览会话；Agent 拉起时传入当前对话标识
     * @author Joker.X
     */
    fun toBrowser(sessionKey: String = AiBrowserSessionKeys.MANUAL) =
        navigate(AiRoutes.Browser(sessionKey = sessionKey))

    /**
     * 打开当前对话调试页。
     *
     * @author Joker.X
     */
    fun toDebug() = navigate(AiRoutes.Debug)

    /**
     * 打开 AI 生图设置页。
     *
     * @author Joker.X
     */
    fun toImageGenSettings() = navigate(AiRoutes.ImageGenSettings)

    /**
     * 打开 AI 生图图库页。
     *
     * @author Joker.X
     */
    fun toImageGenGallery() = navigate(AiRoutes.ImageGenGallery)
    /** 打开定时任务列表页。 */
    fun toScheduledTasks() = navigate(AiRoutes.ScheduledTasks)

    /**
     * 打开定时任务编辑页。
     *
     * @param taskId 待编辑任务标识，空字符串表示新建
     * @param presetId 新建时套用的模板标识，空字符串表示空白任务
     */
    fun toScheduledTaskEditor(taskId: String = "", presetId: String = "") =
        navigate(AiRoutes.ScheduledTaskEditor(taskId = taskId, presetId = presetId))

    /**
     * 打开定时任务详情页。
     *
     * @param taskId 任务标识
     */
    fun toScheduledTaskDetail(taskId: String) = navigate(AiRoutes.ScheduledTaskDetail(taskId = taskId))
}
