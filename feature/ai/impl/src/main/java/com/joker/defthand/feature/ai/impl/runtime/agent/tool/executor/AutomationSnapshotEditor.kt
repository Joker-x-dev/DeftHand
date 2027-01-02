package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.graphics.BitmapFactory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.ai.impl.runtime.convert.SnapshotTarget
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.flatten
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

/**
 * 根据明确指定的应用快照更新本地自动化目标。节点树与截图仅在本地解析。
 * @param subscriptions 订阅存储
 * @param snapshots 快照存储
 */
internal class AutomationSnapshotEditor(
    private val subscriptions: SubscriptionRepository,
    private val snapshots: RuleSnapshotRepository,
) {
    /**
     * @param args 用户指定的编辑范围
     * @return 快照摘要或保存结果
     */
    suspend fun execute(args: ManageAutomationArguments): AgentToolOutcome = withContext(Dispatchers.IO) {
        if (args.op == "snapshot.list") {
            val rows = snapshots.observeSnapshots().first().filter {
                it.nodeJson != null && (args.packageName.isBlank() || args.packageName == it.appId)
            }.sortedByDescending { it.ctime }.take(10)
            return@withContext AgentToolOutcome.success {
                put("snapshots", buildJsonArray {
                    rows.forEach { row ->
                        addJsonObject {
                            put("snapshot_id", row.id.toString())
                            put("package_name", row.appId)
                            put("activity", row.activityId)
                            put("time", row.ctime)
                        }
                    }
                })
            }
        }
        if (!AutomationSteps.validTiming(args) || args.gesture !in setOf("click", "longClick")) {
            return@withContext failure("请检查动作和时间范围")
        }
        if (args.op.endsWith(".timing") && args.delayMs == null && args.durationMs == null) {
            return@withContext failure("请指定延迟或时长")
        }
        when (args.op) {
            "rule.keepRules", "rule.reorder", "rule.timing" -> return@withContext updateRule(args, null)
            "macro.timing", "macro.reorder" -> return@withContext editMacro(args)
        }
        val id = args.snapshotId.toLongOrNull() ?: return@withContext failure("请指定快照编号")
        val row = snapshots.observeSnapshot(id).first() ?: return@withContext failure("快照不存在")
        if (row.appId != args.packageName || row.appId.isBlank() || (args.op !in setOf("rule.create", "macro.create", "snapshot.search") && args.step < 1)) {
            return@withContext failure("请核对快照应用和步骤序号")
        }
        val root = row.nodeSnapshot() ?: return@withContext failure("快照缺少节点树，请重新采集")
        if (args.op == "snapshot.search") {
            val keyword = args.target.trim()
            if (keyword.length < 2) return@withContext failure("请提供至少两个字的目标关键词")
            // 仅返回关键词命中的非输入节点，避免将整棵节点树发给模型。
            val hits = root.flatten().asSequence().map { it.first.attributes }
                .filter { it["editable"] != "true" && it["visibleToUser"] != "false" }
                .flatMap { listOfNotNull(it["text"], it["desc"], it["vid"]) }
                .filter { it.length <= 60 && it.contains(keyword) }.distinct().take(8).toList()
            return@withContext AgentToolOutcome.success {
                put("targets", buildJsonArray { hits.forEach { add(it) } })
            }
        }
        val target = SnapshotTarget.find(root, args.target)
            ?: return@withContext failure("目标不存在或不唯一，请提供完整按钮名称或资源标识")
        if (args.op.startsWith("macro.")) return@withContext editMacro(args, row, target)
        val selector = SnapshotTarget.selector(root, target) ?: return@withContext failure("选择器无法唯一命中目标")
        if (args.op == "rule.create") {
            val name = args.group.trim().ifEmpty { args.target }
            val group = RawSubscription.RawAppGroup(key = 1, name = name, rules = listOf(
                AutomationSteps.timed(
                    RawSubscription.RawAppRule(key = 0, action = args.gesture, actionMaximum = 1, matches = listOf(selector)),
                    args,
                ) ?: return@withContext failure("操作时长无效"),
            ))
            if (!group.valid) return@withContext failure("快照规则校验失败")
            val draft = RawSubscription(id = -1L, name = args.subscription.ifBlank { name }, version = 1,
                apps = listOf(RawSubscription.RawApp(row.appId, null, groups = listOf(group))))
            if (subscriptions.getSubsEntries().any { it.subscription?.name == draft.name }) {
                return@withContext failure("订阅名称重复")
            }
            return@withContext when (val saved = subscriptions.addLocalSubscription(draft)) {
                is SubscriptionImportResult.Success -> AgentToolOutcome.success {
                    put("subscription", saved.subscription.name)
                    put("enabled", false)
                }
                is SubscriptionImportResult.Failure -> failure("规则保存失败")
            }
        }
        updateRule(args, selector)
    }

    /**
     * @param args 目标订阅与编辑范围
     * @param selector 重新定位的选择器，保留步骤时为空
     * @return 校验后的写入结果
     */
    private suspend fun updateRule(args: ManageAutomationArguments, selector: String?): AgentToolOutcome {
        val original = subscriptions.getSubsEntries().singleOrNull { it.subscription?.name == args.subscription }
            ?.takeIf { it.subsItem.updateUrl.isNullOrBlank() }?.subscription
            ?.takeIf { it.id < 0 && it.updateUrl.isNullOrBlank() && it.checkUpdateUrl.isNullOrBlank() }
            ?: return failure("请指定唯一的本地订阅")
        val updated = when (args.op) {
            "rule.keepRules" -> keepRules(original, args)
            "rule.retarget" -> replaceRule(original, args, selector ?: return failure("缺少目标"))
            else -> {
                val app = original.apps.singleOrNull { it.id == args.packageName }
                    ?: return failure("请核对规则应用包名")
                val group = app.groups.singleOrNull { it.name == args.group } ?: return failure("请核对组名")
                val rules = AutomationSteps.rules(group, args, selector) ?: return failure("序号、动作或规则依赖不适用")
                val changed = group.copy(rules = rules)
                if (!changed.valid) return failure("规则校验失败")
                val replacement = app.copy(groups = app.groups.map { if (it === group) changed else it })
                original.copy(apps = original.apps.map { if (it === app) replacement else it })
            }
        } ?: return failure("规则组、序号或匹配条件不适用")
        if (original == updated) return failure("目标未发生变化")
        if (subscriptions.replaceVerified(original, updated) !is SubscriptionImportResult.Success) {
            return failure("规则已变化或保存失败，请重新读取")
        }
        return AgentToolOutcome.success {
            when (args.op) {
                "rule.keepRules" -> put("kept", args.keep.size)
                "rule.reorder" -> put("reordered", args.order.size)
                else -> put("updated_step", args.step)
            }
        }
    }

    /**
     * @param args 编辑参数
     * @param row 原始快照
     * @param node 唯一目标
     * @return 宏更新结果
     */
    private suspend fun editMacro(
        args: ManageAutomationArguments,
        row: RuleSnapshotRow? = null,
        node: NodeSnapshot? = null,
    ): AgentToolOutcome {
        val create = args.op == "macro.create"
        val matches = RecordMacroState.macros.filter { it.name == args.name }
        if (args.name.isBlank() || matches.size != (if (create) 0 else 1)) return failure("请核对录制名称，避免重名")
        val macro = matches.singleOrNull() ?: RecordMacro("", args.name, RecordMacroState.ALL_CATEGORY_ID)
        val point = if (node != null) {
            val image = row?.imagePath ?: return failure("请采集包含完整截图的快照")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(image, bounds)
            val step = if (args.op == "macro.retarget") {
                macro.steps.getOrNull(args.step - 1) ?: return failure("录制步骤不存在")
            } else {
                val type = if (args.gesture == "longClick") RecordStepType.LONG_PRESS else RecordStepType.CLICK
                RecordStep(type, 0f, 0f, durationMs = if (type == RecordStepType.LONG_PRESS) 600 else 40)
            }
            relocate(step, node, bounds.outWidth, bounds.outHeight) ?: return failure("截图或目标坐标无效")
        } else null
        val steps = AutomationSteps.macro(macro.steps, args, point) ?: return failure("请核对步骤序号、顺序与时长")
        if (!RecordMacroState.saveDraft(macro.copy(steps = steps), matches.singleOrNull())) {
            return failure("录制已变化，请重新读取")
        }
        return AgentToolOutcome.success {
            put("name", macro.name)
            put("count", steps.size)
            put("enabled", macro.enabled)
        }
    }

    /**
     * @param message 可操作的失败原因
     * @return 编辑失败结果
     */
    private fun failure(message: String) = AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, message)

    /** 纯数据变换，校验失败时保留原始对象。 */
    companion object {
        /**
         * 线性规则链删除中间步骤时连接相邻保留项，复杂依赖仅允许无悬空引用的删除。
         * @param original 编辑前订阅
         * @param args 保留序号和应用范围
         * @return 校验后的订阅
         */
        fun keepRules(original: RawSubscription, args: ManageAutomationArguments): RawSubscription? {
            val app = original.apps.singleOrNull { candidate ->
                (args.packageName.isBlank() || candidate.id == args.packageName) &&
                    candidate.groups.any { it.name == args.group }
            } ?: return null
            val group = app.groups.singleOrNull { it.name == args.group } ?: return null
            val kept = group.rules.filterIndexed { index, _ -> index + 1 in args.keep }
            if (kept.isEmpty() || kept.size != args.keep.size) return null
            val linear = group.rules.withIndex().all { (index, rule) ->
                rule.key != null && rule.preKeys.orEmpty() == listOfNotNull(group.rules.getOrNull(index - 1)?.key)
            }
            val keys = kept.mapNotNull { it.key }.toSet()
            val rules = kept.mapIndexed { index, rule ->
                if (linear) rule.copy(preKeys = kept.getOrNull(index - 1)?.key?.let { listOf(it) })
                else if (rule.preKeys.orEmpty().all { it in keys }) rule else return null
            }
            val replacement = group.copy(rules = rules)
            if (!replacement.valid) return null
            val changed = app.copy(groups = app.groups.map { if (it === group) replacement else it })
            return original.copy(apps = original.apps.map { if (it === app) changed else it })
        }

        /**
         * @param original 本地订阅
         * @param args 目标范围
         * @param selector 快照验证后的选择器
         * @return 仅替换目标条件的订阅
         */
        fun replaceRule(original: RawSubscription, args: ManageAutomationArguments, selector: String): RawSubscription? {
            val app = original.apps.singleOrNull { it.id == args.packageName } ?: return null
            val group = app.groups.singleOrNull { it.name == args.group } ?: return null
            val rules = group.rules.toMutableList()
            val rule = rules.getOrNull(args.step - 1) ?: return null
            // 复合条件不允许整体丢弃，位置偏移规则也不适用中心重定位。
            if (rule.matches?.size != 1 || !rule.anyMatches.isNullOrEmpty() || rule.position != null ||
                (rule.action == "swipe" && rule.swipeArg?.end != null) ||
                rule.action !in listOf(null, "swipe", "click", "longClick", "clickCenter", "longClickCenter", "clickNode", "longClickNode")
            ) return null
            rules[args.step - 1] = rule.copy(matches = listOf(selector))
            val replacement = group.copy(rules = rules)
            if (!replacement.valid) return null
            val changed = app.copy(groups = app.groups.map { if (it === group) replacement else it })
            return original.copy(apps = original.apps.map { if (it === app) changed else it })
        }

        /**
         * @param step 原始操作
         * @param node 目标节点
         * @param width 截图宽度
         * @param height 截图高度
         * @return 保留手势时长、延迟和输入内容的步骤
         */
        fun relocate(step: RecordStep, node: NodeSnapshot, width: Int, height: Int): RecordStep? {
            if (step.type !in setOf(RecordStepType.CLICK, RecordStepType.LONG_PRESS, RecordStepType.INPUT)) return null
            if (step.type == RecordStepType.INPUT && node.attributes["editable"] != "true") return null
            val (left, top, right, bottom) = listOf("left", "top", "right", "bottom").map {
                node.attributes[it]?.toIntOrNull() ?: return null
            }
            if (left < 0 || top < 0 || right <= left || bottom <= top || right > width || bottom > height) return null
            return step.copy(startX = (left.toFloat() + right) / (2f * width),
                startY = (top.toFloat() + bottom) / (2f * height), path = emptyList())
        }
    }
}
