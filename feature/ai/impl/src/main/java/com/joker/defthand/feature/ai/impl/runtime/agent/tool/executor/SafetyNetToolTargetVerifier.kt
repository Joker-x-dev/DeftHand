package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.graphics.Rect
import com.joker.defthand.feature.ai.impl.runtime.action.AiAction
import com.joker.defthand.feature.ai.impl.runtime.action.SafetyNet
import com.joker.defthand.feature.ai.impl.runtime.action.SafetyVerdict
import com.joker.defthand.feature.ai.impl.runtime.perception.ElementSource
import com.joker.defthand.feature.ai.impl.runtime.perception.ScreenElement
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 执行前目标校验的生产实现。
 *
 * 委托既有 SafetyNet：把快照还原为感知层元素后执行同一套校验逻辑，目标仍存在则通过，
 * 位移则返回新中心点，消失或不可用则拒绝。校验不复制 SafetyNet 的匹配与阈值实现。
 *
 * @author Joker.X
 */
internal class SafetyNetToolTargetVerifier @Inject constructor() : AgentToolTargetVerifier {

    /**
     * 校验快照中的目标节点。
     *
     * @param target 目标节点
     * @param snapshot 目标所属快照的全部节点
     * @return 校验结果
     * @author Joker.X
     */
    override suspend fun verify(
        target: AgentToolNode,
        snapshot: List<AgentToolNode>,
    ): AgentToolTargetVerdict = withContext(Dispatchers.Default) {
        val elements = snapshot.map { node -> node.toScreenElement() }
        when (val verdict = SafetyNet.verify(AiAction.TapElement(target.index), elements)) {
            SafetyVerdict.Proceed -> AgentToolTargetVerdict.Proceed
            is SafetyVerdict.Heal -> AgentToolTargetVerdict.Heal(
                AgentToolPoint(verdict.x, verdict.y),
            )

            is SafetyVerdict.Reject -> AgentToolTargetVerdict.Reject(verdict.reason)
        }
    }

    /**
     * 把工具节点还原为感知层元素。
     *
     * @return 感知层元素
     * @author Joker.X
     */
    private fun AgentToolNode.toScreenElement(): ScreenElement = ScreenElement(
        index = index,
        text = text,
        desc = desc,
        bounds = Rect(bounds.left, bounds.top, bounds.right, bounds.bottom),
        source = ElementSource.NODE,
        clickable = clickable,
        editable = editable,
        resourceId = resourceId,
        className = className,
        hint = hint,
        secret = secret,
    )
}
