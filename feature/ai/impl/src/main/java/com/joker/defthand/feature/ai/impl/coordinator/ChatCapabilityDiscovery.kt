package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.feature.ai.impl.state.authorizationRequest
import com.joker.defthand.feature.ai.impl.state.canRequestAuthorization

/**
 * 主聊天的本地能力查询，候选与拒绝记录仅在本次运行有效。
 * @param catalog 工具偏好与内置目录
 * @param registry 执行条件注册表
 * @param source 实时设备能力
 * @param authorization 前台确认通道
 * @param valid 会话有效性
 */
internal class ChatCapabilityDiscovery(
    private val catalog: AiToolCatalogState,
    private val registry: AgentToolRequirementRegistry,
    private val source: AgentCapabilitySource,
    private val authorization: ChatToolAuthorization,
    private val valid: () -> Boolean,
) {
    /**
     * 明确的单项指令优先在本地提示关闭的工具，避免模型猜测替代操作。
     * @param text 原始指令
     * @param control 当前会话控制器
     * @return 未开启原因，空值表示继续原任务
     */
    suspend fun prepare(text: String, control: AgentRunControl): String? {
        val name = explicitDeviceTool(text) ?: return null
        if (!valid() || control.isCancelled) return "会话已结束"
        val item = catalog.groups.value.flatMap { it.tools }.firstOrNull { it.name == name } ?: return null
        val issue = source.snapshot().unavailableCode(name, registry)
        val title = AiToolDisplay.name(name)
        if (!item.implemented || (issue != null && !issue.canRequestAuthorization())) {
            return "当前设备暂不支持「$title」，未执行。"
        }
        if (catalog.isEnabled(name)) {
            if (issue == null) return null
            // 授权仅补齐设备条件，执行时仍独立检查参数、会话和敏感操作审批。
            val granted = authorization.awaitCard(name, item.requirement, control, 0, false)
            if (!granted || !valid() || control.isCancelled || !catalog.isEnabled(name)) {
                return "「$title」授权已取消或过期，未执行。"
            }
            return source.snapshot().unavailableCode(name, registry)?.let {
                "「$title」仍缺少${ToolAnswerLabels.label(it)}，未执行。"
            }
        }
        discover(name, "", control, 0)
        if (name !in offered) return "请在 AI 设置的工具列表中检查「$title」及专项设置。"
        val result = discover("", name, control, 0)
        return if (valid() && catalog.isEnabled(name)) null else result
    }

    /** 已查询且具备开启入口的候选。 */
    private val offered = mutableSetOf<String>()

    /** 每轮每项仅允许一次开启询问。 */
    private val attempted = mutableSetOf<String>()

    /**
     * 查询功能或为已查询的精确名称申请用户确认，禁止直接执行目标操作。
     * @param query 用户用途或工具名
     * @param enable 待确认的工具名
     * @param control 当前运行控制器
     * @param round 模型轮次
     * @return 简短状态与下一步操作
     */
    suspend fun discover(query: String, enable: String, control: AgentRunControl, round: Int): String {
        if (!valid() || control.isCancelled) return "会话已结束"
        val tools = catalog.groups.value.flatMap { it.tools }
        if (enable.isNotBlank()) {
            if (enable !in offered || !attempted.add(enable)) return "未提供该候选或已询问，请勿重试"
            val tool = tools.firstOrNull { it.name == enable && it.implemented } ?: return "工具不可用"
            if (catalog.isEnabled(enable)) return "已开启"
            val settings = catalog.settings.value
            val approved = authorization.awaitCard(enable, tool.requirement, control, round, true)
            if (!approved || !valid() || control.isCancelled || settings != catalog.settings.value) {
                return "已取消或设置变化，未开启，请勿重试或绕过"
            }
            if (source.snapshot().unavailableCode(enable, registry) != null) return "授权仍未满足，未开启"
            val saved = catalog.enableFromChat(enable, settings) {
                valid() && !control.isCancelled && source.snapshot().unavailableCode(enable, registry) == null
            }
            return if (saved) "已开启 $enable，按当前目录继续，操作仍需独立审批" else "请前往 AI 设置的工具列表检查"
        }
        val term = query.trim().take(80)
        if (term.isBlank()) return "请输入功能关键词"
        val snapshot = source.snapshot()
        val hints = discoveryHints(term)
        val matches = tools.mapNotNull { item ->
            val rank = discoveryRank(item.name, item.description, term, hints)
            if (rank == 0) null else item to rank
        }.sortedByDescending { it.second }.take(4)
        return matches.joinToString("\n") { (item, _) ->
            val name = item.name
            val issue = snapshot.unavailableCode(name, registry)
            val status = when {
                !item.implemented || (issue != null && !issue.canRequestAuthorization()) -> "不可用，勿申请权限"
                !catalog.isEnabled(name) && name in attempted -> "未开启，勿重试"
                !catalog.isEnabled(name) && name in setOf("generate_image", "subagent") -> "需检查 AI 专项设置"
                !catalog.isEnabled(name) -> {
                    offered.add(name)
                    "已关闭，可用 enable=$name 询问用户"
                }
                issue != null -> "待授权 ${ToolAnswerLabels.label(issue)}，调用时提示"
                else -> "已开启，按当前目录调用"
            }
            val needs = item.requirement.authorizationRequest().observed.joinToString("+") { ToolAnswerLabels.label(it.name) }.ifEmpty { "无固定授权" }
            val route = ModelToolGroup.byAction[name]?.let { group ->
                " 调用 ${group.id}(${group.discriminator}=${group.selectorById.getValue(name)})"
            }.orEmpty()
            "$name ${AiToolDisplay.name(name)} $status 需要:$needs$route"
        }.ifEmpty { "未匹配，请换关键词或引导至 AI 模式 → 设置 → 工具列表" }
    }
}

/**
 * 按精确名称、别名、展示名及说明排序。
 * @param name 内置名称
 * @param description 目录说明
 * @param query 查询文本
 * @param hints 本轮共享候选
 * @return 匹配优先级，零表示未命中
 */
internal fun discoveryRank(name: String, description: String, query: String, hints: List<String> = discoveryHints(query)): Int = when {
    query.isBlank() -> 0
    name.equals(query, true) || AiToolDisplay.name(name) == query -> 5
    name in hints -> 4
    ModelToolGroup.byAction[name]?.id == query -> 3
    name.contains(query, true) || AiToolDisplay.name(name).contains(query, true) -> 3
    description.contains(query, true) -> 1
    else -> 0
}

/**
 * 严格匹配单项操作，咨询、否定、复合指令留给模型处理。
 * @param text 本次输入
 * @return 明确指令对应的工具名
 */
internal fun explicitDeviceTool(text: String): String? {
    val command = text.trim().trimEnd('。', '！', '!').removePrefix("请").removePrefix("帮我")
    return when {
        command.matches(Regex("(打开|开启|关闭|关掉)手电筒")) -> "set_flashlight"
        command.matches(Regex("((把)?(屏幕)?亮度调(到|至)[0-9]{1,2}%|调亮(一点)?|调暗(一点)?)")) -> "set_brightness"
        command.matches(Regex("(设置|设|定)(一个|个)?(明天|今天)?(早上|上午|下午|晚上)?[零一二三四五六七八九十两0-9]{1,3}点(半)?的?闹钟")) -> "set_alarm"
        command.matches(Regex("(打开|启动)(微信|支付宝|抖音|设置|相机|地图|浏览器|计算器|QQ)")) -> "launch_app"
        else -> requestedAction(text)
    }
}
