package com.joker.defthand.feature.rule.api.snapshot

import com.joker.defthand.feature.rule.api.selector.FastQuery
import com.joker.defthand.feature.rule.api.selector.NodeAdapter
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * 快照中的单个节点。
 *
 * 与快照审查页展示的文本不同，这里保存**选择器可寻址的全部属性**，因此可以在没有无障碍服务、
 * 也没有目标应用在场的情况下重新用选择器试匹配。
 *
 * 属性统一以字符串保存：数值与布尔在读取时按属性名还原为对应类型，这样落盘格式稳定、
 * 也能容忍不同来源（不同 Android 版本）的属性取值差异。
 *
 * `equals` / `hashCode` 刻意使用**引用相等**：树结构与匹配过程都用节点身份区分节点，
 * 若采用结构相等，两棵同构子树会被当成同一个节点，`index`、兄弟遍历与匹配缓存都会出错。
 *
 * @param name 节点类名，等价于选择器里的节点名
 * @param attributes 可寻址属性，缺失表示该属性为 null
 * @param children 子节点
 * @author Joker.X
 */
@Serializable
class NodeSnapshot(
    val name: String? = null,
    val attributes: Map<String, String> = emptyMap(),
    val children: List<NodeSnapshot> = emptyList(),
) {
    /** 父节点，由构建时挂接，不参与序列化。 */
    @Transient
    var parent: NodeSnapshot? = null
        private set

    init {
        children.forEach { child -> child.parent = this }
    }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)

    override fun toString(): String = attributes["vid"] ?: name ?: "node"
}

/**
 * 布尔属性名。
 *
 * 取值来源与无障碍匹配时使用的一套属性保持一致，避免离线试匹配与真实匹配判定不同。
 */
private val booleanAttributes = setOf(
    "clickable",
    "focusable",
    "checkable",
    "checked",
    "editable",
    "longClickable",
    "visibleToUser",
)

/** 整数属性名。 */
private val intAttributes = setOf(
    "left",
    "top",
    "right",
    "bottom",
    "width",
    "height",
    "childCount",
    "index",
    "depth",
)

/**
 * 快照节点适配器。
 *
 * 把 [NodeSnapshot] 接到选择器引擎上：结构化属性（子节点数量、下标、层级、父节点）直接由树推导，
 * 其余属性按名称还原类型后返回。
 *
 * 离线匹配不启用快速查询：快速查询依赖无障碍服务按 id 反查节点，快照场景没有该能力，
 * 因此 [getFastQueryDescendants] 保持基类默认实现（返回空），调用方必须传 `fastQuery = false`。
 *
 * @author Joker.X
 */
object NodeSnapshotAdapter : NodeAdapter<NodeSnapshot>() {

    override fun getAttr(target: Any, name: String): Any? {
        val node = target as? NodeSnapshot ?: return null
        // 结构化属性优先从树推导，快照不必为它们落盘
        when (name) {
            "parent" -> return node.parent
            "childCount" -> return node.children.size
            "index" -> return node.parent?.children?.indexOfFirst { it === node } ?: 0
            "depth" -> return generateSequence(node.parent) { it.parent }.count()
            "name" -> return node.name
        }
        val raw = node.attributes[name] ?: return null
        return when (name) {
            in booleanAttributes -> raw.toBooleanStrictOrNull()
            in intAttributes -> raw.toIntOrNull()
            else -> raw
        }
    }

    override fun getInvoke(target: Any, name: String, args: List<Any>): Any? {
        val node = target as? NodeSnapshot ?: return null
        return when (name) {
            "getChild" -> node.children.getOrNull((args.firstOrNull() as? Int) ?: return null)

            else -> null
        }
    }

    override fun getName(node: NodeSnapshot): String? = node.name

    override fun getChildCount(node: NodeSnapshot): Int = node.children.size

    override fun getChild(node: NodeSnapshot, index: Int): NodeSnapshot? = node.children.getOrNull(index)

    override fun getParent(node: NodeSnapshot): NodeSnapshot? = node.parent

    override fun getNodeKey(node: NodeSnapshot): Any = node

    override fun getFastQueryDescendants(
        node: NodeSnapshot,
        fastQueryList: List<FastQuery>,
    ): Sequence<NodeSnapshot> = emptySequence()
}

/**
 * 前序遍历展开节点树。
 *
 * 页面按行渲染节点树时使用；[maxDepth] 与采集上限配合，避免异常深度的快照把页面撑爆。
 *
 * @param maxDepth 最大展开层级
 * @return 节点与层级的配对列表
 * @author Joker.X
 */
fun NodeSnapshot.flatten(maxDepth: Int = SNAPSHOT_MAX_DEPTH): List<Pair<NodeSnapshot, Int>> {
    val result = ArrayList<Pair<NodeSnapshot, Int>>()
    fun visit(node: NodeSnapshot, depth: Int) {
        if (depth > maxDepth) return
        result.add(node to depth)
        node.children.forEach { child -> visit(child, depth + 1) }
    }
    visit(this, 0)
    return result
}

/**
 * 节点在树中的层级。
 *
 * @return 层级，根节点为 0
 * @author Joker.X
 */
fun NodeSnapshot.depthOf(): Int = generateSequence(parent) { it.parent }.count()

/** 快照树的最大展开层级。 */
const val SNAPSHOT_MAX_DEPTH: Int = 24
