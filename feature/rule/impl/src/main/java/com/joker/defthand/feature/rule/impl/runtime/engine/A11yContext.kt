package com.joker.defthand.feature.rule.impl.runtime.engine

import android.util.LruCache
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.feature.rule.api.model.ResolvedRule
import com.joker.defthand.core.automation.privilege.boundsInScreen
import com.joker.defthand.feature.rule.api.selector.FastQuery
import com.joker.defthand.feature.rule.api.selector.MatchOptions
import com.joker.defthand.feature.rule.api.selector.NodeAdapter
import com.joker.defthand.feature.rule.api.selector.Selector
import com.joker.defthand.feature.rule.api.selector.TraversalCandidate
import com.joker.defthand.feature.rule.api.selector.relation.RelationExpression
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CancellationException
import com.joker.defthand.core.accessibility.MAX_DESCENDANTS_SIZE
import com.joker.defthand.core.accessibility.isExpired
import com.joker.defthand.core.accessibility.MAX_CHILD_SIZE
import com.joker.defthand.core.accessibility.setGeneratedTime
import com.joker.defthand.core.accessibility.getVid
import com.joker.defthand.core.accessibility.compatChecked
import com.joker.defthand.feature.rule.api.model.appChangeTime

/** 节点缓存上限。 */
private const val MAX_CACHE_SIZE = MAX_DESCENDANTS_SIZE

/** 未包含文本的节点过期阈值。 */
private const val NO_TEXT_EXPIRY_MILLIS = 2000L

/** 包含文本的节点过期阈值。 */
private const val TEXT_EXPIRY_MILLIS = 1000L

/** 读取列表中的下标参数。 */
private fun List<Any>.getInt(index: Int = 0) = get(index) as Int

/**
 * 未过期节点。
 *
 * 系统回收事件后节点会失效，读取缓存前需要按生成时间判断是否仍然可用。
 *
 * @author Joker.X
 */
private val AccessibilityNodeInfo?.notExpiredNode: AccessibilityNodeInfo?
    get() {
        if (this != null) {
            val expiryMillis = if (text == null) NO_TEXT_EXPIRY_MILLIS else TEXT_EXPIRY_MILLIS
            if (isExpired(expiryMillis)) return null
        }
        return this
    }

/**
 * 一次规则查询的节点访问上下文。
 *
 * 选择器遍历会反复访问子节点、父节点与下标，直接调用系统 API 代价高且可能返回失效节点，
 * 因此维护三层缓存：子节点缓存、父节点缓存与下标缓存。
 *
 * 同时通过 [guardInterrupt] 支持协作式中断：顶层活动变化时抛出取消异常，立即结束当前这轮
 * 慢查询，避免阻塞后续事件。
 *
 * @param getRoot 获取当前活跃根节点
 * @param interruptable 是否允许被新事件中断
 * @author Joker.X
 */
class A11yContext(
    private val getRoot: () -> AccessibilityNodeInfo?,
    private val interruptable: Boolean = true,
) {
    /** 规则匹配被新事件中断。 */
    private class RuleMatchInterrupted : CancellationException()

    private var childCache = LruCache<Pair<AccessibilityNodeInfo, Int>, AccessibilityNodeInfo>(MAX_CACHE_SIZE)
    private var indexCache = LruCache<AccessibilityNodeInfo, Int>(MAX_CACHE_SIZE)
    private var parentCache = LruCache<AccessibilityNodeInfo, AccessibilityNodeInfo>(MAX_CACHE_SIZE)

    /** 根节点缓存。 */
    val rootCache = atomic<AccessibilityNodeInfo?>(null)

    /**
     * 清除指定节点子树及其上级的子节点缓存。
     *
     * @param node 起始节点
     * @param visitedNodes 已访问节点集合，用于防御父链环
     * @author Joker.X
     */
    private fun clearChildCache(
        node: AccessibilityNodeInfo,
        visitedNodes: MutableSet<AccessibilityNodeInfo> = mutableSetOf(),
    ) {
        if (!visitedNodes.add(node)) return
        repeat(node.childCount.coerceAtMost(MAX_CHILD_SIZE)) { index ->
            childCache.remove(node to index)?.let { child -> clearChildCache(child, visitedNodes) }
        }
    }

    /**
     * 清空节点缓存。
     *
     * @param eventNode 事件源节点，非空时只清理该节点相关的缓存
     * @author Joker.X
     */
    fun clearNodeCache(eventNode: AccessibilityNodeInfo? = null) {
        if (rootCache.value?.packageName != currentTopActivity.appId) {
            rootCache.value = null
        }
        if (eventNode != null) {
            clearChildCache(eventNode)
            parentCache.get(eventNode)?.let { parent ->
                getPureIndex(eventNode)?.let { index -> childCache.put(parent to index, eventNode) }
            }
            if (rootCache.value == eventNode) {
                rootCache.value = eventNode
            } else {
                return
            }
        }
        try {
            childCache.evictAll()
            parentCache.evictAll()
            indexCache.evictAll()
        } catch (_: Exception) {
            // 部分机型上缓存不一致会导致清除失败，直接重建缓存
            childCache = LruCache(MAX_CACHE_SIZE)
            indexCache = LruCache(MAX_CACHE_SIZE)
            parentCache = LruCache(MAX_CACHE_SIZE)
        }
    }

    private var lastAppChangeTime = appChangeTime

    /**
     * 顶层应用变化时清空节点缓存。
     *
     * @return 本次调用是否执行了清理
     * @author Joker.X
     */
    fun clearOldAppNodeCache(): Boolean {
        if (appChangeTime != lastAppChangeTime) {
            lastAppChangeTime = appChangeTime
            clearNodeCache()
            return true
        }
        return false
    }

    /** 当前正在匹配的规则。 */
    var currentRule: ResolvedRule? = null

    /** 中断信号，递增表示有新事件到达。 */
    @Volatile
    var interruptKey = 0
    private var interruptInnerKey = 0

    /**
     * 检查是否需要中断当前匹配。
     *
     * 只有在存在更高优先级的可执行规则时才中断，否则继续完成当前查询。
     *
     * @author Joker.X
     */
    private fun guardInterrupt() {
        if (!interruptable) return
        if (interruptInnerKey == interruptKey) return
        interruptInnerKey = interruptKey
        val rule = currentRule ?: return
        if (!activityRuleFlow.value.activePriority) return
        if (!activityRuleFlow.value.currentRules.any { it === rule }) return
        if (rule.isPriority()) return
        throw RuleMatchInterrupted()
    }

    /**
     * 读取根节点。
     *
     * @return 根节点
     * @author Joker.X
     */
    private fun getA11Root(): AccessibilityNodeInfo? {
        guardInterrupt()
        return getRoot()
    }

    /**
     * 读取子节点。
     *
     * @param node 父节点
     * @param index 子节点下标
     * @return 子节点
     * @author Joker.X
     */
    private fun getA11Child(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? {
        guardInterrupt()
        return node.getChild(index)?.setGeneratedTime()
    }

    /**
     * 读取父节点。
     *
     * @param node 子节点
     * @return 父节点
     * @author Joker.X
     */
    private fun getA11Parent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        guardInterrupt()
        return node.parent?.setGeneratedTime()
    }

    /**
     * 按文本查找节点。
     *
     * @param node 查询根节点
     * @param value 文本
     * @return 匹配节点列表
     * @author Joker.X
     */
    private fun getA11ByText(node: AccessibilityNodeInfo, value: String): List<AccessibilityNodeInfo> {
        guardInterrupt()
        return node.findAccessibilityNodeInfosByText(value).apply {
            forEach { it.setGeneratedTime() }
        }
    }

    /**
     * 按视图 ID 查找节点。
     *
     * @param node 查询根节点
     * @param value 视图 ID
     * @return 匹配节点列表
     * @author Joker.X
     */
    private fun getA11ById(node: AccessibilityNodeInfo, value: String): List<AccessibilityNodeInfo> {
        guardInterrupt()
        return node.findAccessibilityNodeInfosByViewId(value).apply {
            forEach { it.setGeneratedTime() }
        }
    }

    /**
     * 执行快速查询。
     *
     * @param node 查询根节点
     * @param fastQuery 快速查询条件
     * @return 匹配节点列表
     * @author Joker.X
     */
    private fun getFastQueryNodes(
        node: AccessibilityNodeInfo,
        fastQuery: FastQuery,
    ): List<AccessibilityNodeInfo> = when (fastQuery) {
        is FastQuery.Id -> getA11ById(node, fastQuery.value)
        is FastQuery.Text -> getA11ByText(node, fastQuery.value)
        is FastQuery.Vid -> getA11ById(node, "${node.packageName}:id/${fastQuery.value}")
    }

    /**
     * 读取缓存根节点。
     *
     * @param node 当前节点，与根节点相同时返回 null
     * @return 根节点
     * @author Joker.X
     */
    private fun getCacheRoot(node: AccessibilityNodeInfo? = null): AccessibilityNodeInfo? {
        if (rootCache.value.notExpiredNode == null) {
            rootCache.value = getA11Root()
        }
        if (node == rootCache.value) return null
        return rootCache.value
    }

    /**
     * 读取缓存父节点。
     *
     * @param node 子节点
     * @return 父节点
     * @author Joker.X
     */
    private fun getCacheParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (getCacheRoot() == node) return null
        parentCache.get(node).notExpiredNode?.let { return it }
        return getA11Parent(node).apply {
            if (this != null) parentCache.put(node, this) else rootCache.value = node
        }
    }

    /**
     * 读取缓存子节点。
     *
     * @param node 父节点
     * @param index 子节点下标
     * @return 子节点
     * @author Joker.X
     */
    private fun getCacheChild(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? {
        if (index !in 0 until node.childCount) return null
        return childCache.get(node to index).notExpiredNode
            ?: getA11Child(node, index)?.also { child ->
                indexCache.put(child, index)
                parentCache.put(child, node)
                childCache.put(node to index, child)
            }
    }

    /**
     * 读取已缓存的下标。
     *
     * @param node 节点
     * @return 下标，未缓存时返回 null
     * @author Joker.X
     */
    private fun getPureIndex(node: AccessibilityNodeInfo): Int? = indexCache.get(node)

    /**
     * 读取节点下标，未缓存时通过父节点计算。
     *
     * @param node 节点
     * @return 下标
     * @author Joker.X
     */
    private fun getCacheIndex(node: AccessibilityNodeInfo): Int {
        indexCache.get(node)?.let { return it }
        getCacheChildren(getCacheParent(node)).forEachIndexed { index, child ->
            if (child == node) {
                indexCache.put(node, index)
                return index
            }
        }
        return 0
    }

    /**
     * 计算节点深度。
     *
     * 异常应用的父链可能成环，需要记录已访问节点。
     *
     * @param node 节点
     * @return 深度，父链成环时返回 null
     * @author Joker.X
     */
    private fun getCacheDepth(node: AccessibilityNodeInfo): Int? {
        val visitedNodes = mutableSetOf<AccessibilityNodeInfo>()
        var current: AccessibilityNodeInfo = node
        var depth = 0
        while (visitedNodes.add(current)) {
            current = getCacheParent(current) ?: return depth
            depth++
        }
        return null
    }

    /**
     * 读取全部子节点。
     *
     * @param node 父节点
     * @return 子节点序列
     * @author Joker.X
     */
    private fun getCacheChildren(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> {
        if (node == null) return emptySequence()
        return sequence {
            repeat(node.childCount.coerceAtMost(MAX_CHILD_SIZE)) { index ->
                val child = getCacheChild(node, index) ?: return@sequence
                yield(child)
            }
        }
    }

    private var tempVid: CharSequence? = null
    private var tempVidNode: AccessibilityNodeInfo? = null

    /**
     * 读取节点视图 ID，同一节点重复读取时复用结果。
     *
     * @param node 节点
     * @return 视图 ID
     * @author Joker.X
     */
    private fun getTempVid(node: AccessibilityNodeInfo): CharSequence? {
        if (node !== tempVidNode) {
            tempVid = node.getVid()
            tempVidNode = node
        }
        return tempVid
    }

    /**
     * 读取选择器属性。
     *
     * @param node 节点
     * @param name 属性名
     * @return 属性值
     * @author Joker.X
     */
    private fun getCacheAttr(node: AccessibilityNodeInfo, name: String): Any? = when (name) {
        "id" -> node.viewIdResourceName
        "vid" -> getTempVid(node)

        "name" -> node.className
        "text" -> node.text
        "desc" -> node.contentDescription

        "clickable" -> node.isClickable
        "focusable" -> node.isFocusable
        "checkable" -> node.isCheckable
        "checked" -> node.compatChecked

        "editable" -> node.isEditable
        "longClickable" -> node.isLongClickable
        "visibleToUser" -> node.isVisibleToUser

        "left" -> node.boundsInScreen.left
        "top" -> node.boundsInScreen.top
        "right" -> node.boundsInScreen.right
        "bottom" -> node.boundsInScreen.bottom

        "width" -> node.boundsInScreen.width()
        "height" -> node.boundsInScreen.height()

        "index" -> getCacheIndex(node)
        "depth" -> getCacheDepth(node)
        "childCount" -> node.childCount

        "parent" -> getCacheParent(node)

        else -> null
    }

    /**
     * 无障碍节点适配器。
     *
     * 把选择器引擎的节点遍历全部落到带缓存的访问方法上。
     *
     * @author Joker.X
     */
    private inner class A11yNodeAdapter : NodeAdapter<AccessibilityNodeInfo>() {
        override fun getAttr(target: Any, name: String): Any? = when (target) {
            is AccessibilityNodeInfo -> getCacheAttr(target, name)
            else -> null
        }

        override fun getInvoke(target: Any, name: String, args: List<Any>): Any? = when (target) {
            is AccessibilityNodeInfo -> when (name) {
                "getChild" -> getCacheChild(target, args.getInt())
                else -> null
            }

            else -> null
        }

        override fun getName(node: AccessibilityNodeInfo): String? = node.className?.toString()

        override fun getChildCount(node: AccessibilityNodeInfo): Int =
            node.childCount.coerceAtMost(MAX_CHILD_SIZE)

        override fun getChild(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? =
            getCacheChild(node, index)

        override fun getParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? =
            getCacheParent(node)

        override fun getNodeKey(node: AccessibilityNodeInfo): Any = node

        override fun getRoot(node: AccessibilityNodeInfo): AccessibilityNodeInfo? = getCacheRoot()

        override fun getDescendants(
            node: AccessibilityNodeInfo,
        ): Sequence<AccessibilityNodeInfo> = sequence {
            val visitedNodes = mutableSetOf(node)
            val stack = getCacheChildren(node).toMutableList()
            if (stack.isEmpty()) return@sequence
            stack.reverse()
            val tempNodes = mutableListOf<AccessibilityNodeInfo>()
            do {
                val top = stack.removeAt(stack.lastIndex)
                if (!visitedNodes.add(top)) continue
                yield(top)
                for (childNode in getCacheChildren(top)) tempNodes.add(childNode)
                if (tempNodes.isNotEmpty()) {
                    for (index in tempNodes.size - 1 downTo 0) stack.add(tempNodes[index])
                    tempNodes.clear()
                }
            } while (stack.isNotEmpty())
        }.take(MAX_DESCENDANTS_SIZE)

        override fun traverseChildren(
            node: AccessibilityNodeInfo,
            relationExpression: RelationExpression,
        ): Sequence<TraversalCandidate<AccessibilityNodeInfo>> = sequence {
            repeat(node.childCount.coerceAtMost(MAX_CHILD_SIZE)) { offset ->
                relationExpression.maxOffset?.let { if (offset > it) return@sequence }
                if (relationExpression.checkOffset(offset)) {
                    getCacheChild(node, offset)?.let { child ->
                        yield(TraversalCandidate(child, offset))
                    }
                }
            }
        }

        override fun traversePreviousSiblings(
            node: AccessibilityNodeInfo,
            relationExpression: RelationExpression,
        ): Sequence<TraversalCandidate<AccessibilityNodeInfo>> = sequence {
            val parentVal = getCacheParent(node) ?: return@sequence
            // 快速查询得到的节点可能没有下标缓存，此时退化为顺序遍历
            val index = getPureIndex(node)
            if (index != null) {
                var current = index - 1
                var offset = 0
                while (0 <= current && current < parentVal.childCount) {
                    relationExpression.maxOffset?.let { if (offset > it) return@sequence }
                    if (relationExpression.checkOffset(offset)) {
                        getCacheChild(parentVal, current)?.let { child ->
                            yield(TraversalCandidate(child, offset))
                        }
                    }
                    current--
                    offset++
                }
            } else {
                val list = getCacheChildren(parentVal).takeWhile { it != node }.toMutableList()
                list.reverse()
                for ((offset, sibling) in list.withIndex()) {
                    if (relationExpression.maxOffset?.let { offset > it } == true) break
                    if (relationExpression.checkOffset(offset)) {
                        yield(TraversalCandidate(sibling, offset))
                    }
                }
            }
        }

        override fun traverseFollowingSiblings(
            node: AccessibilityNodeInfo,
            relationExpression: RelationExpression,
        ): Sequence<TraversalCandidate<AccessibilityNodeInfo>> {
            val parentVal = getCacheParent(node) ?: return emptySequence()
            val index = getPureIndex(node)
            return if (index != null) {
                sequence {
                    var current = index + 1
                    var offset = 0
                    while (0 <= current && current < parentVal.childCount) {
                        relationExpression.maxOffset?.let { if (offset > it) return@sequence }
                        if (relationExpression.checkOffset(offset)) {
                            getCacheChild(parentVal, current)?.let { child ->
                                yield(TraversalCandidate(child, offset))
                            }
                        }
                        current++
                        offset++
                    }
                }
            } else {
                sequence {
                    getCacheChildren(parentVal)
                        .dropWhile { it != node }
                        .drop(1)
                        .forEachIndexed { offset, sibling ->
                            if (relationExpression.maxOffset?.let { offset > it } == true) {
                                return@sequence
                            }
                            if (relationExpression.checkOffset(offset)) {
                                yield(TraversalCandidate(sibling, offset))
                            }
                        }
                }
            }
        }

        override fun traverseDescendants(
            node: AccessibilityNodeInfo,
            relationExpression: RelationExpression,
        ): Sequence<TraversalCandidate<AccessibilityNodeInfo>> = sequence {
            val visitedNodes = mutableSetOf(node)
            val stack = getCacheChildren(node).toMutableList()
            if (stack.isEmpty()) return@sequence
            stack.reverse()
            val tempNodes = mutableListOf<AccessibilityNodeInfo>()
            var offset = 0
            do {
                val top = stack.removeAt(stack.lastIndex)
                if (!visitedNodes.add(top)) continue
                if (relationExpression.checkOffset(offset)) {
                    yield(TraversalCandidate(top, offset))
                }
                offset++
                if (offset > MAX_DESCENDANTS_SIZE) return@sequence
                relationExpression.maxOffset?.let { if (offset > it) return@sequence }
                for (childNode in getCacheChildren(top)) tempNodes.add(childNode)
                if (tempNodes.isNotEmpty()) {
                    for (index in tempNodes.size - 1 downTo 0) stack.add(tempNodes[index])
                    tempNodes.clear()
                }
            } while (stack.isNotEmpty())
        }

        override fun getFastQueryDescendants(
            node: AccessibilityNodeInfo,
            fastQueryList: List<FastQuery>,
        ): Sequence<AccessibilityNodeInfo> = sequence {
            val yieldedKeys = mutableSetOf(getNodeKey(node))
            for (fastQuery in fastQueryList) {
                for (childNode in getFastQueryNodes(node, fastQuery)) {
                    if (yieldedKeys.add(getNodeKey(childNode))) yield(childNode)
                }
            }
        }
    }

    private val adapter = A11yNodeAdapter()

    /**
     * 在指定节点或根节点上执行一次选择器匹配。
     *
     * @param node 查询起点
     * @param selector 已编译的选择器
     * @param options 匹配选项
     * @return 命中的节点
     * @author Joker.X
     */
    fun querySelfOrSelector(
        node: AccessibilityNodeInfo,
        selector: Selector,
        options: MatchOptions,
    ): AccessibilityNodeInfo? {
        if (selector.isMatchRoot) {
            return selector.match(getCacheRoot() ?: return null, adapter, options)
        }
        selector.match(node, adapter, options)?.let { return it }
        return adapter.querySelector(node, selector, options)
    }

    /**
     * 按规则的全部选择器查询目标节点。
     *
     * 判定顺序为：任一命中 → 全部命中 → 排除命中 → 全部排除，任一环节不满足即判定未命中。
     *
     * @param rule 目标规则
     * @param node 查询起点
     * @return 命中的节点，未命中时返回 null
     * @author Joker.X
     */
    fun queryRule(rule: ResolvedRule, node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        currentRule = rule
        try {
            val queryNode = if (rule.matchRoot) getCacheRoot() else node
            queryNode ?: return null
            var resultNode: AccessibilityNodeInfo? = null
            if (rule.anyMatches.isNotEmpty()) {
                for (selector in rule.anyMatches) {
                    resultNode = querySelfOrSelector(queryNode, selector, rule.matchOptions)
                    if (resultNode != null) break
                }
                if (resultNode == null) return null
            }
            for (selector in rule.matches) {
                resultNode = querySelfOrSelector(queryNode, selector, rule.matchOptions) ?: return null
            }
            for (selector in rule.excludeMatches) {
                querySelfOrSelector(queryNode, selector, rule.matchOptions)?.let { return null }
            }
            if (rule.excludeAllMatches.isNotEmpty()) {
                val allExcluded = rule.excludeAllMatches.all { selector ->
                    querySelfOrSelector(queryNode, selector, rule.matchOptions) == null
                }
                if (!allExcluded) return null
            }
            return resultNode
        } finally {
            currentRule = null
        }
    }
}
