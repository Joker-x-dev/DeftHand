package com.joker.defthand.feature.ai.api.rule

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.flatten
import java.io.IOException

/**
 * 规则编辑器按快照特征选择一章内置参考资料，不依赖模型的工具调用能力。
 * @param file 内置资源名
 */
internal enum class RuleKnowledge(private val file: String) {
    /** 常规节点定位。 */
    NODES("nodes"),
    /** 重复标识消歧。 */
    REPEATED("repeated"),
    /** 变化文字定位。 */
    DYNAMIC("dynamic"),
    /** 修改已有条件。 */
    REPAIR("repair"),
    /** 候选校验失败。 */
    VERIFY("verify");

    /** @return 只读内置章节，资源缺失时保留基础提示 */
    fun read(): String = try {
        AppRuntimeContext.application.assets.open("skills/convert-rule/references/$file.md")
            .bufferedReader().use { it.readText().trim().take(160) }
    } catch (_: IOException) {
        ""
    }

    /** 快照特征与资料的对应关系。 */
    companion object {
        /** 稳定标识与可见文字。 */
        private val anchors = listOf("vid", "id", "text", "desc")

        /**
         * @param root 完整快照
         * @param target 指定目标
         * @param editing 是否已有匹配条件
         * @return 最相关的单个章节
         */
        fun select(root: NodeSnapshot, target: NodeSnapshot, editing: Boolean): RuleKnowledge {
            if (listOf("text", "desc").any { target.attributes[it].orEmpty().any(Char::isDigit) }) return DYNAMIC
            val keys = anchors.filter { !target.attributes[it].isNullOrBlank() }
            val repeated = root.flatten().any { (node, _) ->
                node !== target && keys.any { node.attributes[it] == target.attributes[it] }
            }
            return when {
                repeated -> REPEATED
                editing -> REPAIR
                else -> NODES
            }
        }
    }
}
