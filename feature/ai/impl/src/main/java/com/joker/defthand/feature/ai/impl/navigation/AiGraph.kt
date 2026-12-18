package com.joker.defthand.feature.ai.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.view.AgentDebugRoute
import com.joker.defthand.feature.ai.impl.view.AgentToolsRoute
import com.joker.defthand.feature.ai.impl.view.AiIslandSettingsRoute
import com.joker.defthand.feature.ai.impl.view.ImageGenGalleryRoute
import com.joker.defthand.feature.ai.impl.view.ImageGenSettingsRoute
import com.joker.defthand.feature.ai.impl.view.AiMemoryRoute
import com.joker.defthand.feature.ai.impl.view.AiConversationTitleSettingsRoute
import com.joker.defthand.feature.ai.impl.view.AiSettingsRoute
import com.joker.defthand.feature.ai.impl.view.AiSkillsRoute
import com.joker.defthand.feature.ai.impl.view.AiSpeechInputSettingsRoute
import com.joker.defthand.feature.ai.impl.view.AiSpeechOssSettingsRoute
import com.joker.defthand.feature.ai.impl.view.AiSpeechOutputSettingsRoute
import com.joker.defthand.feature.ai.impl.view.WebToolsSettingsRoute
import com.joker.defthand.feature.ai.impl.view.BrowserRoute
import com.joker.defthand.feature.ai.impl.view.McpServerCallsRoute
import com.joker.defthand.feature.ai.impl.view.McpServerHostRoute
import com.joker.defthand.feature.ai.impl.view.McpServersRoute
import com.joker.defthand.feature.ai.impl.view.SubagentSettingsRoute
import com.joker.defthand.feature.ai.impl.view.ModelDownloadRoute
import com.joker.defthand.feature.ai.impl.view.ModelRoute
import com.joker.defthand.feature.ai.impl.view.ProviderEditorRoute
import com.joker.defthand.feature.ai.impl.view.ProviderModelsRoute
import com.joker.defthand.feature.ai.impl.view.ProviderModelEditRoute
import com.joker.defthand.feature.ai.impl.view.ScheduledTaskDetailRoute
import com.joker.defthand.feature.ai.impl.view.ScheduledTaskEditorRoute
import com.joker.defthand.feature.ai.impl.view.ScheduledTasksRoute

/**
 * AI 功能域导航图。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.aiGraph() {
    entry<AiRoutes.Models> {
        ModelRoute()
    }
    entry<AiRoutes.ModelDownload> {
        ModelDownloadRoute()
    }
    entry<AiRoutes.ProviderEditor> { key ->
        ProviderEditorRoute(navKey = key)
    }
    entry<AiRoutes.ProviderModels> { key ->
        ProviderModelsRoute(navKey = key)
    }
    entry<AiRoutes.ProviderModelEdit> { key ->
        ProviderModelEditRoute(navKey = key)
    }
    entry<AiRoutes.Settings> {
        AiSettingsRoute()
    }
    entry<AiRoutes.Island> {
        AiIslandSettingsRoute()
    }
    entry<AiRoutes.Memory> {
        AiMemoryRoute()
    }
    entry<AiRoutes.Tools> {
        AgentToolsRoute()
    }
    entry<AiRoutes.McpServers> {
        McpServersRoute()
    }
    entry<AiRoutes.McpServerHost> {
        McpServerHostRoute()
    }
    entry<AiRoutes.McpServerCalls> {
        McpServerCallsRoute()
    }
    entry<AiRoutes.Skills> {
        AiSkillsRoute()
    }
    entry<AiRoutes.Subagents> {
        SubagentSettingsRoute()
    }
    entry<AiRoutes.SpeechInput> {
        AiSpeechInputSettingsRoute()
    }
    entry<AiRoutes.SpeechOutput> {
        AiSpeechOutputSettingsRoute()
    }
    entry<AiRoutes.SpeechOss> {
        AiSpeechOssSettingsRoute()
    }
    entry<AiRoutes.ConversationTitle> {
        AiConversationTitleSettingsRoute()
    }
    entry<AiRoutes.WebTools> {
        WebToolsSettingsRoute()
    }
    entry<AiRoutes.Browser> { key ->
        BrowserRoute(navKey = key)
    }
    entry<AiRoutes.Debug> {
        AgentDebugRoute()
    }
    entry<AiRoutes.ImageGenSettings> {
        ImageGenSettingsRoute()
    }
    entry<AiRoutes.ImageGenGallery> {
        ImageGenGalleryRoute()
    }
    entry<AiRoutes.ScheduledTasks> {
        ScheduledTasksRoute()
    }
    entry<AiRoutes.ScheduledTaskEditor> { key ->
        ScheduledTaskEditorRoute(navKey = key)
    }
    entry<AiRoutes.ScheduledTaskDetail> { key ->
        ScheduledTaskDetailRoute(navKey = key)
    }
}
