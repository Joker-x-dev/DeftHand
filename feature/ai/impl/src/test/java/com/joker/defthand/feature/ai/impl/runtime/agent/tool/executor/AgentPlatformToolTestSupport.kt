package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.Skill

/**
 * 应用切换、时间提醒与技能读取执行器的测试假实现。
 *
 * 记录执行器发出的检索、启动、时钟写入与技能读取请求，并按预设结果回放，
 * 使参数校验、筛选分页、路径约束与错误码映射可以在无设备、无 assets 的 JVM 环境中验证。
 *
 * @author Joker.X
 */
internal class FakeAgentAppController : AgentAppController {

    /** 本应用包名。 */
    var self = "com.example.deft"

    /** 本应用包名。 */
    override val selfPackageName: String
        get() = self

    /** 预置检索结果。 */
    var searchResult: AgentAppSearch = AgentAppSearch.Results(entries = emptyList(), matched = 0)

    /** 收到的检索请求。 */
    val searches: MutableList<Triple<String, Boolean, Int>> = mutableListOf()

    /** 已安装包名集合。 */
    var installed: Set<String> = emptySet()

    /** 应用显示名到包名的映射。 */
    var labels: Map<String, String> = emptyMap()

    /** 预置启动结果。 */
    var launchResult: AgentAppLaunch =
        AgentAppLaunch.Started("com.example.app", "示例应用", "main")

    /** 收到的启动请求。 */
    val launches: MutableList<Pair<String, AgentLaunchDisplay>> = mutableListOf()

    /** 预置 URI 打开结果。 */
    var uriResult: AgentUriOpen = AgentUriOpen.Opened("https")

    /** 收到的 URI。 */
    val uris: MutableList<String> = mutableListOf()

    override fun search(query: String, includeSystem: Boolean, limit: Int): AgentAppSearch {
        searches += Triple(query, includeSystem, limit)
        return searchResult
    }

    override fun isInstalled(packageName: String): Boolean = packageName in installed

    override fun resolveLabel(label: String): String? = labels[label]

    override suspend fun launch(packageName: String, display: AgentLaunchDisplay): AgentAppLaunch {
        launches += packageName to display
        return launchResult
    }

    override suspend fun openUri(uri: String): AgentUriOpen {
        uris += uri
        return uriResult
    }
}

/**
 * 系统时钟应用读写能力假实现。
 *
 * @author Joker.X
 */
internal class FakeAgentClockController : AgentClockController {

    /** 预置闹钟写入结果。 */
    var alarmWriteResult: AgentClockWrite = AgentClockWrite.Accepted

    /** 预置计时器写入结果。 */
    var timerWriteResult: AgentClockWrite = AgentClockWrite.Accepted

    /** 预置闹钟读取结果。 */
    var alarmReadResult: AgentAlarmRead = AgentAlarmRead.Data(emptyList())

    /** 预置计时器读取结果。 */
    var timerReadResult: AgentTimerRead = AgentTimerRead.Data(emptyList())

    /** 收到的闹钟参数。 */
    val alarmSpecs: MutableList<AgentAlarmSpec> = mutableListOf()

    /** 收到的计时器参数。 */
    val timerSpecs: MutableList<AgentTimerSpec> = mutableListOf()

    override suspend fun setAlarm(spec: AgentAlarmSpec): AgentClockWrite {
        alarmSpecs += spec
        return alarmWriteResult
    }

    override suspend fun setTimer(spec: AgentTimerSpec): AgentClockWrite {
        timerSpecs += spec
        return timerWriteResult
    }

    override suspend fun readAlarms(): AgentAlarmRead = alarmReadResult

    override suspend fun readTimers(): AgentTimerRead = timerReadResult
}

/**
 * 技能数据来源假实现。
 *
 * @author Joker.X
 */
internal class FakeAgentSkillSource : AgentSkillSource {

    /** 预置技能列表。 */
    var skillList: List<Skill> = emptyList()

    /** 技能目录内的资源。 */
    var resourcesBySkill: Map<String, List<String>> = emptyMap()

    /** 预置技能正文。 */
    var skillTexts: Map<String, AgentSkillRead> = emptyMap()

    /** 预置资源读取结果，键为「技能 id/相对路径」。 */
    val resourceResults: MutableMap<String, AgentSkillResourceRead> = mutableMapOf()

    /** 收到的正文读取技能 id。 */
    val skillReads: MutableList<String> = mutableListOf()

    /** 收到的资源读取请求。 */
    val resourceReads: MutableList<Pair<String, String>> = mutableListOf()

    override fun skills(): List<Skill> = skillList

    override fun resources(skillId: String): List<String> = resourcesBySkill[skillId].orEmpty()

    override fun readSkill(skillId: String): AgentSkillRead {
        skillReads += skillId
        return skillTexts[skillId]
            ?: AgentSkillRead.Content("skills/$skillId/SKILL.md", "技能正文")
    }

    override fun readResource(skillId: String, relativePath: String): AgentSkillResourceRead {
        resourceReads += skillId to relativePath
        return resourceResults[skillId + "/" + relativePath]
            ?: AgentSkillResourceRead.Content(relativePath, "资源正文")
    }
}
