package com.joker.defthand.feature.ai.api.rule

import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotMatcher
import com.joker.defthand.feature.rule.api.snapshot.flatten
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 用 AI 为规则编写选择器。
 *
 * 关键约定：**模型只负责"提议"，是否可用一律由本地引擎判定**。
 * 快照保存了选择器可寻址的全部属性，因此候选选择器可以当场用 [NodeSnapshotMatcher] 在真快照上试匹配：
 * 只有"语法合法 **且命中用户指定的那个节点**"的候选才会返回给页面，其余带着原因丢弃（可再喂回模型做下一轮）。
 * 这样即使模型完全不认识目标应用，也不会把编造的选择器写进订阅。
 *
 * @author Joker.X
 */
object RuleSelectorAuthoring {

    /** 节点表最多列出的行数：快照动辄上千节点，必须裁剪后进提示词。 */
    private const val NODE_TABLE_LIMIT = 60

    /** 单个候选选择器的最大长度，防止模型返回一整段脚本。 */
    private const val SELECTOR_MAX_LENGTH = 240

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * 经过本地引擎验证的候选。
     *
     * @param selector 选择器文本
     * @param matchCount 在目标快照里的命中节点数（越接近 1 越精确）
     * @author Joker.X
     */
    data class Suggestion(
        val selector: String,
        val matchCount: Int,
    )

    /**
     * 一次生成的结果。
     *
     * @param suggestions 通过验证的候选，按命中数量升序（越精确越靠前）
     * @param rejected 未通过验证的候选与原因，可直接拼进下一轮提示词
     * @author Joker.X
     */
    data class Outcome(
        val suggestions: List<Suggestion>,
        val rejected: List<String> = emptyList(),
    )

    /**
     * 请求模型给出候选选择器，并用本地引擎验证。
     *
     * @param engineProvider 推理引擎提供者（用户在 AI 页选择的模型）
     * @param root 目标快照根节点
     * @param target 用户指定的目标节点
     * @param intent 用户对目标的自然语言描述，例如"开屏广告的跳过按钮"
     * @param existingSelectors 规则里已有的选择器，避免重复
     * @return 验证结果
     * @author Joker.X
     */
    suspend fun suggest(
        engineProvider: AiEngineProvider,
        root: NodeSnapshot,
        target: NodeSnapshot,
        intent: String,
        existingSelectors: List<String> = emptyList(),
    ): Outcome {
        val table = buildNodeTable(root, target)
        val messages = listOf(
            AiMessage(AiRole.System, SYSTEM_PROMPT),
            AiMessage(AiRole.User, buildUserPrompt(table, intent, existingSelectors)),
        )
        val response = engineProvider.current().chat(messages)
        if (response !is AiResponse.Success) {
            val reason = response::class.simpleName.orEmpty()
            return Outcome(emptyList(), listOf("模型调用失败：$reason"))
        }
        // 提示词与原始输出都落日志：判定"是模型没给出可用选择器，还是解析/校验丢了"需要依据
        val candidates = parseSelectors(response.content).take(MAX_CANDIDATES)
        if (candidates.isEmpty()) {
            return Outcome(emptyList(), listOf("模型输出里没有可解析的选择器"))
        }
        val first = verify(root, target, candidates)
        if (first.suggestions.isNotEmpty()) return first
        // 一轮全被否掉时把"为什么不行"回炉一次：本地验证能说出确切的失败原因，比让用户自己重试有效
        val retryMessages = messages + listOf(
            AiMessage(
                AiRole.User,
                "上一轮这些选择器没有通过本地验证：\n" + first.rejected.joinToString("\n") +
                    "\n请重新给出最多 3 条，务必命中目标节点。",
            ),
        )
        val retryResponse = engineProvider.current().chat(retryMessages)
        val retryContent = (retryResponse as? AiResponse.Success)?.content ?: return first
        val retryCandidates = parseSelectors(retryContent).take(MAX_CANDIDATES)
        if (retryCandidates.isEmpty()) return first
        val second = verify(root, target, retryCandidates)
        return if (second.suggestions.isNotEmpty()) second else first
    }

    /** 一次最多验证的候选数量。 */
    const val MAX_CANDIDATES: Int = 4

    /**
     * 按关键词定位目标节点并生成候选。
     *
     * 供"没有选定节点、只说得清想要什么"的页面（订阅编辑页、规则组页）直接调用。
     *
     * @param engineProvider 推理引擎提供者
     * @param root 目标快照根节点
     * @param keyword 关键词或目标描述
     * @param existingSelectors 已有选择器，避免重复
     * @return 生成结果；关键词在快照里找不到节点时为空
     * @author Joker.X
     */
    suspend fun suggestByKeyword(
        engineProvider: AiEngineProvider,
        root: NodeSnapshot,
        keyword: String,
        existingSelectors: List<String> = emptyList(),
    ): Outcome? {
        val target = resolveTargetByKeyword(root, keyword) ?: return null
        return suggest(
            engineProvider = engineProvider,
            root = root,
            target = target,
            intent = keyword,
            existingSelectors = existingSelectors,
        )
    }

    /**
     * 用本地引擎验证候选选择器。
     *
     * @param root 目标快照根节点
     * @param target 用户指定的目标节点
     * @param candidates 候选选择器
     * @return 通过验证的候选与失败原因
     * @author Joker.X
     */
    fun verify(
        root: NodeSnapshot,
        target: NodeSnapshot,
        candidates: List<String>,
    ): Outcome {
        val suggestions = mutableListOf<Suggestion>()
        val rejected = mutableListOf<String>()
        candidates
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= SELECTOR_MAX_LENGTH }
            .distinct()
            .forEach { selector ->
                if (SelectorDiagnostics.diagnose(selector) != null) {
                    rejected += "$selector → 语法非法"
                    return@forEach
                }
                val result = NodeSnapshotMatcher.match(root, selector)
                // 节点用引用相等判定身份，因此这里能确认"命中的是不是用户选的那个节点"
                if (result.matchedNodes.none { node -> node === target }) {
                    rejected += "$selector → 未命中目标节点（命中其它节点 ${result.matchedNodes.size} 个）"
                    return@forEach
                }
                suggestions += Suggestion(selector = selector, matchCount = result.matchedNodes.size)
            }
        return Outcome(suggestions = suggestions.sortedBy { it.matchCount }, rejected = rejected)
    }

    /**
     * 不指定目标时自动挑一个最可能的目标节点。
     *
     * 面向"我也说不清要选哪个"的用户：优先取可点击、子树最小、且带文本或标识的节点——
     * 这类节点通常就是用户想点的那个控件（容器往往又大又没有 name）。
     *
     * @param root 快照根节点
     * @return 自动挑出的目标节点，快照里没有可用节点时为空
     * @author Joker.X
     */
    fun resolveAutoTarget(root: NodeSnapshot): NodeSnapshot? = root.flatten()
        .map { (node, _) -> node }
        .filter { node -> isAddressable(node) || node.attributes["clickable"] == "true" }
        .sortedWith(
            compareByDescending<NodeSnapshot> { node -> node.attributes["clickable"] == "true" }
                .thenBy { node -> node.flatten().size },
        )
        .firstOrNull()

    /**
     * 按关键词在快照里定位目标节点。
     *
     * 用户往往说不出节点属性，只会说"跳过广告"这类词：这里在节点的 text/desc/vid/id/name 里做包含匹配，
     * 命中多个时取**子树最小**的那个——容器节点通常也带同名文本，但真正可点的控件在更深更小的节点上。
     *
     * @param root 快照根节点
     * @param keyword 关键词
     * @return 目标节点，找不到时为空
     * @author Joker.X
     */
    fun resolveTargetByKeyword(root: NodeSnapshot, keyword: String): NodeSnapshot? {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return null
        return root.flatten()
            .map { (node, _) -> node }
            .filter { node -> KEYWORD_ATTRIBUTES.any { name -> node.attributes[name]?.contains(trimmed, ignoreCase = true) == true } }
            .minByOrNull { node -> node.flatten().size }
    }

    /** 关键词匹配用的属性：都是用户能直接看到或说出来的字段。 */
    private val KEYWORD_ATTRIBUTES = listOf("text", "desc", "vid", "id", "name")

    /**
     * 节点表：目标节点所在的上下文（祖先链 + 同层兄弟 + 目标子树）与少量同类锚点。
     *
     * 只列可寻址属性，并限定行数：提示词必须能塞进本地小模型的上下文。
     *
     * @param root 快照根节点
     * @param target 目标节点
     * @return 带编号的节点表
     * @author Joker.X
     */
    fun buildNodeTable(root: NodeSnapshot, target: NodeSnapshot): List<NodeTableRow> {
        val all = root.flatten()
        val targetIndex = all.indexOfFirst { (node, _) -> node === target }
        if (targetIndex < 0) return emptyList()
        // 目标节点的祖先链：模型据此写"父子/兄弟"这类结构关系
        val ancestorIds = generateSequence(target.parent) { node -> node.parent }
            .map { node -> System.identityHashCode(node) }
            .toSet()
        val rows = mutableListOf<NodeTableRow>()
        all.forEachIndexed { index, (node, depth) ->
            val isTarget = node === target
            val isAncestor = System.identityHashCode(node) in ancestorIds
            if (rows.size < NODE_TABLE_LIMIT && (isTarget || isAncestor || isAddressable(node))) {
                rows += NodeTableRow(
                    index = index,
                    depth = depth,
                    name = node.name.orEmpty(),
                    attributes = addressableAttributes(node),
                    isTarget = isTarget,
                )
            }
        }
        return rows
    }

    /**
     * 节点表的一行。
     *
     * @param index 节点在快照前序遍历里的下标（提示词里用它指代节点）
     * @param depth 层级
     * @param name 节点类名
     * @param attributes 可寻址属性，形如 `text="跳过" vid="skip"`
     * @param isTarget 是否用户指定的目标节点
     * @author Joker.X
     */
    data class NodeTableRow(
        val index: Int,
        val depth: Int,
        val name: String,
        val attributes: String,
        val isTarget: Boolean,
    )

    /**
     * 解析模型输出里的选择器列表。
     *
     * 兼容两种形态：`{"selectors":["..."]}` 与被裸数组，且容忍前后说明文字。
     *
     * @param content 模型输出
     * @return 选择器列表，解析不了时为空
     * @author Joker.X
     */
    internal fun parseSelectors(content: String): List<String> = runCatching {
        val start = content.indexOfFirst { it == '{' || it == '[' }
        val end = content.lastIndexOfFirst { it == '}' || it == ']' }
        if (start < 0 || end <= start) return emptyList()
        when (val element = json.parseToJsonElement(content.substring(start, end + 1))) {
            is JsonObject -> element["selectors"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content }
            is JsonArray -> element.mapNotNull { it.jsonPrimitive.content }
            else -> null
        }.orEmpty()
    }.getOrDefault(emptyList())

    /** 取最后一个匹配字符的下标（Kotlin 标准库没有 lastIndexOfFirst）。 */
    private inline fun String.lastIndexOfFirst(predicate: (Char) -> Boolean): Int {
        for (index in indices.reversed()) {
            if (predicate(this[index])) return index
        }
        return -1
    }

    /** 节点是否带可寻址的锚点属性。 */
    private fun isAddressable(node: NodeSnapshot): Boolean =
        addressableAttributes(node).isNotEmpty()

    /** 拼接可寻址属性，顺序固定便于模型对照。 */
    private fun addressableAttributes(node: NodeSnapshot): String = ATTRIBUTE_ORDER
        .mapNotNull { name ->
            node.attributes[name]?.takeIf { it.isNotBlank() }?.let { value -> "$name=\"$value\"" }
        }
        .joinToString(" ")

    /** 进提示词的属性白名单与顺序。 */
    private val ATTRIBUTE_ORDER = listOf("vid", "text", "desc", "id", "name", "clickable", "editable")

    /** 提示词里对节点的简短描述，仅用于日志。 */
    private fun describe(node: NodeSnapshot): String =
        node.name.orEmpty() + " " + addressableAttributes(node).take(80)

    /**
     * 组装用户提示。
     *
     * @param table 节点表
     * @param intent 用户意图
     * @param existingSelectors 已有选择器
     * @return 提示文本
     * @author Joker.X
     */
    private fun buildUserPrompt(
        table: List<NodeTableRow>,
        intent: String,
        existingSelectors: List<String>,
    ): String = buildString {
        append("用户想要选中的控件：").append(intent.ifBlank { "（未描述，请按目标节点推断）" }).append('\n')
        append("目标节点编号：").append(table.firstOrNull { it.isTarget }?.index ?: -1).append('\n')
        if (existingSelectors.isNotEmpty()) {
            append("规则里已有这些选择器（不要重复）：").append(existingSelectors.joinToString(" / ")).append('\n')
        }
        append("快照节点表（缩进表示层级，#编号 供引用）：\n")
        table.forEach { row ->
            append("  ".repeat(row.depth.coerceAtMost(6)))
            append('#').append(row.index).append(' ').append(row.name)
            if (row.attributes.isNotEmpty()) append(' ').append(row.attributes)
            if (row.isTarget) append("   <== 目标节点")
            append('\n')
        }
    }

    /** 系统提示：约束输出形态与"只能用节点表里的信息"。 */
    private const val SYSTEM_PROMPT =
        "你是 Android 无障碍选择器作者。用户会给你一份界面节点表和一个目标节点，" +
            "请写出能在该节点表上**唯一命中目标节点**的选择器。规则：\n" +
            "1. 只能使用节点表里出现过的节点名、属性名与属性值，禁止编造属性或取值；\n" +
            "2. 优先用 vid、text、desc 这类稳定锚点，其次才用结构关系（父子、兄弟、层级）；\n" +
            "3. 选择器语法示例：[vid=\"skip\"]、[text=\"跳过\"]、@[vid=\"close\"]、[vid=\"a\"] < [vid=\"b\"]、" +
            "[text^=\"青少年\"]、[vid=\"rv\"] > [text*=\"广告\"]；\n" +
            "4. 只输出 JSON：{\"selectors\":[\"选择器1\",\"选择器2\"]}，最多 3 条，按把握从大到小；\n" +
            "5. 不要输出解释、注释或多余文字。"
}
