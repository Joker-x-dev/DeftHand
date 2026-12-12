package com.joker.defthand.feature.ai.impl.runtime.agent.tool

/**
 * 屏幕观察工具的参数契约。
 *
 * 统一 [AgentScreenToolCatalog] 的 Schema 默认值与执行器的取值裁剪，保证模型看到的默认值、
 * 参数上下界与运行期解析结果一致。默认值与上下界对齐 Eta 的 `observe_screen`：默认只返回
 * UI 节点、不附截图，节点数默认 60，允许范围 1 到 120。
 *
 * @author Joker.X
 */
internal object AgentScreenObservationContract {

    /** 是否附截图的默认值。 */
    const val DEFAULT_INCLUDE_SCREENSHOT = false

    /** 是否返回 UI 节点的默认值。 */
    const val DEFAULT_INCLUDE_UI_TREE = true

    /** 单次返回节点数的默认值。 */
    const val DEFAULT_MAX_NODES = 60

    /** 单次返回节点数的最小值。 */
    const val MIN_MAX_NODES = 1

    /** 单次返回节点数的最大值。 */
    const val MAX_MAX_NODES = 120

    /**
     * 把请求的节点数裁剪到合法范围。
     *
     * 模型可能传出越界值或负值，执行器按闭区间裁剪而不是拒绝整次观察，
     * 避免参数越界导致模型拿不到任何界面信息。
     *
     * @param requested 模型请求的节点数
     * @return 位于 [MIN_MAX_NODES] 与 [MAX_MAX_NODES] 之间的节点数
     * @author Joker.X
     */
    fun clampMaxNodes(requested: Int): Int = requested.coerceIn(MIN_MAX_NODES, MAX_MAX_NODES)
}
