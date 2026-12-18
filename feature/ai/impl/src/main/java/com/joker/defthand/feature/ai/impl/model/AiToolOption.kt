package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings

/**
 * 工具目录分组开关。
 *
 * 与 [AgentToolCatalogSettings] 的布尔字段一一对应，描述单个工具参与发布前必须开启的分组开关。
 * 分组开关缺失时工具不会进入工具目录，工具页据此把整组或单项开关回写到持久化设置。
 *
 * @author Joker.X
 */
internal enum class AiToolOption {

    /** 文件与终端分组。 */
    TERMINAL_TOOLS,

    /** 网页与浏览器分组。 */
    BROWSER_TOOLS,

    /** 设备直接控制分组。 */
    DEVICE_DIRECT_TOOLS,

    /** 设备敏感读取分组。 */
    DEVICE_SENSITIVE_READ_TOOLS,

    /** 设备敏感操作分组。 */
    DEVICE_SENSITIVE_ACTION_TOOLS,

    /** 技能 GitHub 发现开关。 */
    SKILL_GITHUB_DISCOVERY,

    /** 技能 GitHub 安装开关。 */
    SKILL_GITHUB_INSTALL,

    /** 记忆工具分组。 */
    MEMORY_TOOLS,

    /** 记忆写入开关。 */
    MEMORY_WRITABLE,

    /** 本地网页搜索开关。 */
    LOCAL_WEB_SEARCH,

    /** 定时任务管理工具开关。 */
    SCHEDULED_TASKS;

    /**
     * 判断分组开关是否开启。
     *
     * @param settings 工具目录设置
     * @return 开启时为 true
     * @author Joker.X
     */
    fun isEnabled(settings: AiToolCatalogSettings): Boolean = when (this) {
        TERMINAL_TOOLS -> settings.terminalTools
        BROWSER_TOOLS -> settings.browserTools
        DEVICE_DIRECT_TOOLS -> settings.deviceDirectTools
        DEVICE_SENSITIVE_READ_TOOLS -> settings.deviceSensitiveReadTools
        DEVICE_SENSITIVE_ACTION_TOOLS -> settings.deviceSensitiveActionTools
        SKILL_GITHUB_DISCOVERY -> settings.skillGitHubDiscovery
        SKILL_GITHUB_INSTALL -> settings.skillGitHubInstall
        MEMORY_TOOLS -> settings.memoryTools
        MEMORY_WRITABLE -> settings.memoryWritable
        LOCAL_WEB_SEARCH -> settings.localWebSearch
        SCHEDULED_TASKS -> settings.scheduledTasks
    }

    /**
     * 开启分组开关。
     *
     * @param settings 工具目录设置
     * @return 开启该开关后的设置
     * @author Joker.X
     */
    fun enabled(settings: AiToolCatalogSettings): AiToolCatalogSettings = when (this) {
        TERMINAL_TOOLS -> settings.copy(terminalTools = true)
        BROWSER_TOOLS -> settings.copy(browserTools = true)
        DEVICE_DIRECT_TOOLS -> settings.copy(deviceDirectTools = true)
        DEVICE_SENSITIVE_READ_TOOLS -> settings.copy(deviceSensitiveReadTools = true)
        DEVICE_SENSITIVE_ACTION_TOOLS -> settings.copy(deviceSensitiveActionTools = true)
        SKILL_GITHUB_DISCOVERY -> settings.copy(skillGitHubDiscovery = true)
        SKILL_GITHUB_INSTALL -> settings.copy(skillGitHubInstall = true)
        MEMORY_TOOLS -> settings.copy(memoryTools = true)
        MEMORY_WRITABLE -> settings.copy(memoryWritable = true)
        LOCAL_WEB_SEARCH -> settings.copy(localWebSearch = true)
        SCHEDULED_TASKS -> settings.copy(scheduledTasks = true)
    }

    /**
     * 关闭分组开关。
     *
     * @param settings 工具目录设置
     * @return 关闭该开关后的设置
     * @author Joker.X
     */
    fun disabled(settings: AiToolCatalogSettings): AiToolCatalogSettings = when (this) {
        TERMINAL_TOOLS -> settings.copy(terminalTools = false)
        BROWSER_TOOLS -> settings.copy(browserTools = false)
        DEVICE_DIRECT_TOOLS -> settings.copy(deviceDirectTools = false)
        DEVICE_SENSITIVE_READ_TOOLS -> settings.copy(deviceSensitiveReadTools = false)
        DEVICE_SENSITIVE_ACTION_TOOLS -> settings.copy(deviceSensitiveActionTools = false)
        SKILL_GITHUB_DISCOVERY -> settings.copy(skillGitHubDiscovery = false)
        SKILL_GITHUB_INSTALL -> settings.copy(skillGitHubInstall = false)
        MEMORY_TOOLS -> settings.copy(memoryTools = false)
        MEMORY_WRITABLE -> settings.copy(memoryWritable = false)
        LOCAL_WEB_SEARCH -> settings.copy(localWebSearch = false)
        SCHEDULED_TASKS -> settings.copy(scheduledTasks = false)
    }
}
