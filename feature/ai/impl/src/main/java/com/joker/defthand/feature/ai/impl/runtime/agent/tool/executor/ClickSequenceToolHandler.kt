package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.json.addJsonObject
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * click_sequence 工具参数。
 *
 * @param indices 按顺序点击的节点编号
 * @param observationId 与全部编号来自同一次观察的快照标识
 * @param intervalMs 相邻点击间隔
 * @author Joker.X
 */
@Serializable
internal data class ClickSequenceArguments(
    val indices: List<Int>,
    @SerialName("observation_id")
    val observationId: String,
    @SerialName("interval_ms")
    val intervalMs: Int = 100,
)

/**
 * 原子连点工具执行器。
 *
 * 先一次性解析并校验全部目标，再按顺序点击，避免点中一半后界面变化导致后续目标失效。
 * 任一目标在点击前失效时整组不执行；点击过程中手势派发失败则返回已完成的数量。
 *
 * @param resolver 节点目标解析器
 * @param verifier 执行前目标校验接口
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class ClickSequenceToolHandler(
    private val resolver: AgentNodeTargetResolver,
    private val verifier: AgentToolTargetVerifier,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<ClickSequenceArguments>(
    name = NAME,
    argumentsSerializer = ClickSequenceArguments.serializer(),
) {

    /**
     * 执行原子连点。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ClickSequenceArguments): AgentToolOutcome {
        if (arguments.indices.isEmpty() || arguments.indices.size > MAX_TARGETS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "indices 需要 1 到 " + MAX_TARGETS + " 个节点编号。",
            )
        }
        val planned = ArrayList<PlannedTap>(arguments.indices.size)
        for (index in arguments.indices) {
            val target = when (val resolved = resolver.resolve(index, arguments.observationId)) {
                is AgentNodeTargetOutcome.Found -> resolved
                is AgentNodeTargetOutcome.Missing ->
                    return AgentToolOutcome.failure(resolved.code, resolved.message)
            }
            val point = when (val verdict = verifier.verify(target.node, target.observation.nodes)) {
                AgentToolTargetVerdict.Proceed -> AgentToolPoint(target.node.centerX, target.node.centerY)
                is AgentToolTargetVerdict.Heal -> verdict.point
                is AgentToolTargetVerdict.Reject ->
                    return AgentToolOutcome.failure(AgentToolErrorCodes.TARGET_LOST, verdict.reason)
            }
            planned += PlannedTap(index = index, label = target.node.label, point = point,
                healed = point.x != target.node.centerX || point.y != target.node.centerY)
        }
        val interval = arguments.intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        val tapped = ArrayList<Int>(planned.size)
        for ((position, target) in planned.withIndex()) {
            if (!gateway.tap(target.point)) {
                return AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.ACTION_FAILED,
                    message = "第 " + (position + 1) + " 个点击未派发成功；已点击 " + tapped.size + " 个。",
                ) {
                    put("tapped", buildJsonArray { tapped.forEach { add(it) } })
                }
            }
            tapped += target.index
            if (position < planned.lastIndex) delay(interval.toLong())
        }
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("points", buildJsonArray {
                planned.forEach { tap ->
                    addJsonObject {
                        put("index", tap.index)
                        put("x", tap.point.x.roundToInt())
                        put("y", tap.point.y.roundToInt())
                        put("label", tap.label.take(80))
                        put("healed", tap.healed)
                    }
                }
            })
            put("count", tapped.size)
            put("interval_ms", interval)
            put("tapped", buildJsonArray { tapped.forEach { add(it) } })
        }
    }

    /**
     * 预先解析的点击目标。
     *
     * @param index 节点编号
     * @param label 节点标签
     * @param point 点击坐标
     * @author Joker.X
     */
    private data class PlannedTap(
        val index: Int,
        val label: String,
        val point: AgentToolPoint,
        val healed: Boolean,
    )

    /** 工具名与限制。 */
    companion object {

        /** 工具名。 */
        const val NAME = "click_sequence"

        /** 单次最多连点数量。 */
        private const val MAX_TARGETS = 10

        /** 最小点击间隔。 */
        private const val MIN_INTERVAL_MS = 100

        /** 最大点击间隔。 */
        private const val MAX_INTERVAL_MS = 2000
    }
}
