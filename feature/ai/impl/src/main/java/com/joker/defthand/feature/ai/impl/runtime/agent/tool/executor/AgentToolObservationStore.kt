package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.api.model.agent.ModelImage

/**
 * 最近一次观察快照仓库。
 *
 * 只保留最近一次观察，模型传入的 observation_id 必须与该快照一致；快照由观察类工具在采集完成后
 * 写入，节点类工具按 id 与 index 取用。仓库属于跨步骤共享的运行期状态，以 [Singleton] 注入，
 * 不使用全局可变单例。
 *
 * 观察类工具写入时使用与节点采集相同的节点模型，快照的界面指纹因此可以由快照自身计算，
 * 不依赖生产方另传签名。
 *
 * @author Joker.X
 */
@Singleton
internal class AgentToolObservationStore @Inject constructor() {

    /** 最近一次观察快照。 */
    private val current = AtomicReference<AgentToolObservation?>(null)

    /**
     * 写入新的观察快照。
     *
     * @param nodes 快照节点列表，供模型按 index 定位
     * @param screenshotSize 采集时附图的像素尺寸
     * @param capturedAtMillis 采集时刻，默认取当前时间
     * @param screenshot 采集时的编码截图，供步骤截图复用
     * @param fingerprintNodes 用于界面指纹比对的节点子集，默认与 [nodes] 相同
     * @return 写入的快照
     * @author Joker.X
     */
    fun record(
        nodes: List<AgentToolNode>,
        screenshotSize: AgentToolSize? = null,
        capturedAtMillis: Long = System.currentTimeMillis(),
        screenshot: com.joker.defthand.feature.ai.api.model.agent.ModelImage? = null,
        fingerprintNodes: List<AgentToolNode> = nodes,
    ): AgentToolObservation {
        val observation = AgentToolObservation(
            id = UUID.randomUUID().toString(),
            nodes = nodes,
            capturedAtMillis = capturedAtMillis,
            screenshotSize = screenshotSize,
            screenshot = screenshot,
            fingerprintNodes = fingerprintNodes,
        )
        current.set(observation)
        return observation
    }

    /**
     * 读取最近一次观察快照。
     *
     * @return 最近一次快照，尚无观察时为 null
     * @author Joker.X
     */
    fun latest(): AgentToolObservation? = current.get()

    /**
     * 按标识读取观察快照。
     *
     * @param id 模型传入的 observation_id
     * @return 标识匹配的快照，不匹配或尚无观察时为 null
     * @author Joker.X
     */
    fun find(id: String): AgentToolObservation? = current.get()?.takeIf { it.id == id }

    /** 清空观察快照。 */
    fun clear() {
        current.set(null)
    }
}