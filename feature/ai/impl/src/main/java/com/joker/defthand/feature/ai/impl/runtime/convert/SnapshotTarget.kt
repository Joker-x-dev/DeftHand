package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.api.rule.RuleSelectorAuthoring
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.flatten
import kotlinx.serialization.json.JsonPrimitive

/** 共用快照定位与规则引擎校验，避免按相似文本误选节点。 */
internal object SnapshotTarget {
    /** 可直接用于规则的属性，资源标识优先。 */
    private val keys = listOf("id", "vid", "text", "desc")

    /**
     * @param root 保存的快照树
     * @param keyword 完整资源标识、文本或描述
     * @return 唯一可见目标
     */
    fun find(root: NodeSnapshot, keyword: String): NodeSnapshot? =
        root.flatten().map { it.first }.singleOrNull { node ->
            keyword.isNotBlank() && node.attributes["visibleToUser"] != "false" &&
                keys.any { node.attributes[it] == keyword }
        }

    /**
     * @param root 快照树
     * @param target 操作目标
     * @return 经规则引擎验证且仅命中目标的选择器
     */
    fun selector(root: NodeSnapshot, target: NodeSnapshot): String? {
        val parts = keys.mapNotNull { key ->
            target.attributes[key]?.takeIf { it.isNotBlank() }?.let { "[$key=" + JsonPrimitive(it) + "]" }
        }
        val candidates = parts + parts.joinToString("")
        return RuleSelectorAuthoring.verify(root, target, candidates)
            .suggestions.firstOrNull { it.matchCount == 1 }?.selector
    }
}
