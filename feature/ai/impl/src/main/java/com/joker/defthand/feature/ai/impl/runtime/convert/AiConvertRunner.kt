package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.impl.runtime.skill.Skill
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.record.api.state.RecordMacroState
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 转换目标。
 *
 * @author Joker.X
 */
enum class AiConvertTarget {
    /** 录制宏。 */
    MACRO,

    /** 规则（gkd 订阅）。 */
    RULE,
}

/**
 * 一次转换的结果。
 *
 * @author Joker.X
 */
sealed interface AiConvertOutcome {

    /**
     * 已保存。
     *
     * @param name 保存后的名称
     * @param count 保存的步骤或规则条数
     * @author Joker.X
     */
    data class Saved(val name: String, val count: Int) : AiConvertOutcome

    /**
     * 无法转换。
     *
     * @param reason 面向用户的原因
     * @author Joker.X
     */
    data class NotConvertible(val reason: String) : AiConvertOutcome
}

/**
 * 把一次执行转换为录制或规则。
 *
 * 转换由对话触发，不再使用弹窗：用户原话即是筛选要求（例如「不要输入那一段」），
 * 名称优先取用户指定的名称，未指定时由模型概括成短名。
 *
 * @param engineProvider 推理引擎提供者
 * @param subscriptionRepository 订阅仓库，规则保存在其中
 * @author Joker.X
 */
@Singleton
class AiConvertRunner @Inject constructor(
    private val engineProvider: AiEngineProvider,
    private val subscriptionRepository: SubscriptionRepository,
) {

    /**
     * 执行转换并保存。
     *
     * @param target 转换目标
     * @param task 原始任务描述
     * @param steps 执行步骤，按顺序且序号从 1 开始
     * @param userPrompt 用户的这句话，作为筛选与命名依据
     * @return 转换结果
     * @author Joker.X
     */
    suspend fun convert(
        target: AiConvertTarget,
        task: String,
        steps: List<AiStepEvent>,
        userPrompt: String,
        skill: Skill? = null,
    ): AiConvertOutcome {
        if (steps.isEmpty()) return AiConvertOutcome.NotConvertible(NO_RECORD)

        // 用户这句话连同技能说明一起交给模型：是否删改步骤由模型判断，代码不预设筛选词。
        val refined = AiConvertRefiner.refine(
            engineProvider = engineProvider,
            task = task,
            steps = steps,
            userPrompt = userPrompt,
            skillGuidance = skill?.body.orEmpty(),
        )
        // 筛选完全交给模型：技能正文已说明「默认保留全部步骤」，模型按用户要求判断是否删改。
        val drop = refined?.drop.orEmpty()
        // drop 以步骤序号为基准，先筛出保留与排除的步骤。
        val keptSteps = if (drop.isEmpty()) {
            steps
        } else {
            steps.filterIndexed { index, _ -> (index + 1) !in drop }
        }
        val droppedSteps = if (drop.isEmpty()) {
            emptyList()
        } else {
            steps.filterIndexed { index, _ -> (index + 1) in drop }
        }
        val name = resolveConvertName(refined?.name.orEmpty(), task)

        val artifact = when (target) {
            AiConvertTarget.MACRO -> buildMacro(task, keptSteps, refined?.delays.orEmpty(), drop, name)
            AiConvertTarget.RULE -> buildRule(task, keptSteps, name)
        }
        if (artifact is Failed) return AiConvertOutcome.NotConvertible(artifact.reason)
        val built = artifact as Built

        val verdict = AiConvertVerifier.verify(
            engineProvider = engineProvider,
            task = task,
            userPrompt = userPrompt,
            targetLabel = if (target == AiConvertTarget.MACRO) "录制" else "规则",
            result = built.lines,
            dropped = droppedSteps.map { it.actionDescription },
        )
        if (verdict != null && !verdict.ok) {
            // 校验不通过时不保存，直接把原因交给用户，便于补充要求后重试。
            return AiConvertOutcome.NotConvertible(verdict.reason.ifBlank { VERIFY_FAILED })
        }
        built.save()
        return AiConvertOutcome.Saved(name = name, count = built.count)
    }

    /**
     * 构建录制并准备保存动作。
     *
     * @param task 任务描述
     * @param steps 保留的步骤
     * @param delays 等待时长调整
     * @param drop 被排除的步骤序号
     * @param name 名称
     * @return 产物
     * @author Joker.X
     */
    private fun buildMacro(
        task: String,
        steps: List<AiStepEvent>,
        delays: Map<Int, Long>,
        drop: Set<Int>,
        name: String,
    ): Artifact {
        val result = AiStepToMacroConverter.convert(task, steps, delays = delays, drop = drop)
        val macro = result.macro ?: return Failed(NO_STEP)
        val lines = macro.steps.mapIndexed { index, step -> (index + 1).toString() + ". " + step }
        return Built(
            lines = lines,
            count = macro.steps.size,
            save = { RecordMacroState.addMacro(macro.steps, name.ifBlank { macro.name }) },
        )
    }

    /**
     * 构建规则并准备保存动作。
     *
     * @param task 任务描述
     * @param steps 保留的步骤
     * @param name 名称
     * @return 产物
     * @author Joker.X
     */
    private suspend fun buildRule(task: String, steps: List<AiStepEvent>, name: String): Artifact {
        // 规则靠选择器匹配，文本输入、坐标点击与滑动都没有可匹配节点，必须先告知具体是第几步。
        val reasons = AiStepToRuleConverter.unsupportedReasons(steps)
        if (reasons.isNotEmpty()) return Failed(reasons.joinToString("；"))
        if (!AiStepToRuleConverter.canConvert(steps)) return Failed(NO_STEP)
        val appId = steps.firstOrNull { it.foregroundPackage.isNotBlank() }?.foregroundPackage
            ?: return Failed(NO_APP)
        val appName = resolveAppName(appId)
        val subscription = AiStepToRuleConverter.convert(task, appId, appName, steps)
            ?: return Failed(NO_STEP)
        // 送给校验的是「这条规则做什么」，不能是名称字段：规则名常常为空，
        // 空描述会让模型误判成产物没有动作。
        val lines = subscription.apps.flatMap { app -> app.groups.flatMap { it.rules } }
            .mapIndexed { index, rule -> (index + 1).toString() + ". " + describeRule(rule) }
        return Built(
            lines = lines,
            count = lines.size,
            save = {
                subscriptionRepository.updateSubscription(
                    subscription.copy(name = name.ifBlank { subscription.name }),
                )
            },
        )
    }

    /**
     * 规则的文字描述。
     *
     * @param rule 规则
     * @return 描述文本，例如「click [text='搜索']」
     * @author Joker.X
     */
    private fun describeRule(rule: RawSubscription.RawAppRule): String {
        val action = rule.action?.ifBlank { null } ?: "rule"
        val matches = rule.matches?.joinToString(" ").orEmpty()
        return if (matches.isBlank()) action else action + " " + matches
    }

    /**
     * 读取应用的显示名称。
     *
     * @param packageName 应用包名
     * @return 应用名，读取失败时为 null
     * @author Joker.X
     */
    private fun resolveAppName(packageName: String): String? = runCatching {
        val manager = AppRuntimeContext.application.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()

    /** 构建好的产物。 */
    private class Built(
        val lines: List<String>,
        val count: Int,
        val save: suspend () -> Unit,
    ) : Artifact

    /**
     * 构建失败的产物。
     *
     * @param reason 失败原因
     * @author Joker.X
     */
    private class Failed(val reason: String) : Artifact

    /** 产物基类。 */
    private sealed interface Artifact

    private companion object {
        /** 没有可转换的执行记录。 */
        const val NO_RECORD = "没有可转换的执行记录"

        /** 没有可转换的步骤。 */
        const val NO_STEP = "没有可转换的操作步骤"

        /** 没有识别到目标应用。 */
        const val NO_APP = "没有识别到目标应用"

        /** 校验未通过但模型没有给出原因。 */
        const val VERIFY_FAILED = "转换结果与要求不一致"

    }
}
/**
 * 名称最大长度：越短越好读，超出按字符截断。
 */
internal const val CONVERT_NAME_MAX_LENGTH = 12

/**
 * 解析保存名称。
 *
 * 优先级：模型按用户要求给出的名称 > 任务描述的短名；两者都为空时用默认名。
 *
 * @param modelName 模型给出的名称
 * @param task 任务描述
 * @return 名称
 * @author Joker.X
 */
internal fun resolveConvertName(modelName: String, task: String): String {
    val candidate = modelName.trim().ifBlank { task.trim() }
    return candidate.take(CONVERT_NAME_MAX_LENGTH).ifBlank { "AI 任务" }
}
