package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 观察快照中的 UI 节点。
 *
 * 节点以纯数据表达编号、文本、内容描述、屏幕范围与交互属性，供节点类工具按 index 定位目标；
 * 快照不持有系统节点实例，避免节点在系统回收后仍被引用。
 *
 * @param index 快照内编号，仅在该快照内有效
 * @param text 节点文本
 * @param desc 节点内容描述
 * @param bounds 节点屏幕范围
 * @param clickable 是否可点击
 * @param editable 是否为可输入控件
 * @param secret 是否为密码控件，内容不得回填给模型
 * @param resourceId 资源标识短名
 * @param className 控件类名短名
 * @param hint 输入框提示文本
 * @param focused 是否持有输入焦点
 * @param states 控件此刻成立的状态集合
 * @param error 输入框错误文本
 * @author Joker.X
 */
internal data class AgentToolNode(
    val index: Int,
    val text: String? = null,
    val desc: String? = null,
    val bounds: AgentToolBounds = AgentToolBounds(0, 0, 0, 0),
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val secret: Boolean = false,
    val resourceId: String? = null,
    val className: String? = null,
    val hint: String? = null,
    val focused: Boolean = false,
    val states: Set<String> = emptySet(),
    val error: String? = null,
) {

    /** 用于展示与匹配的名称，优先文本，其次内容描述。 */
    val label: String
        get() = text?.takeIf { it.isNotBlank() } ?: desc.orEmpty()

    /** 节点中心点横坐标。 */
    val centerX: Float
        get() = bounds.centerX

    /** 中心点纵坐标。 */
    val centerY: Float
        get() = bounds.centerY
}

/**
 * 一次屏幕观察快照。
 *
 * 快照是节点类工具的唯一寻址依据：[id] 对上模型传入的 observation_id，[nodes] 提供 index 映射，
 * [capturedAtMillis] 与节点指纹共同用于执行前判断快照是否过期，
 * [screenshotSize] 支撑截图坐标空间换算。
 *
 * @param id 快照标识
 * @param nodes 快照节点列表
 * @param capturedAtMillis 采集时刻
 * @param screenshotSize 采集时附图的像素尺寸，无附图时为 null
 * @param screenshot 采集时的编码截图，供步骤截图复用，无附图时为 null
 * @param fingerprintNodes 仅由无障碍节点树产生的节点子集，用于与执行期实时采集比对界面变化；
 *   与 [nodes] 分离，避免 OCR 融合节点让界面指纹恒不相等
 * @author Joker.X
 */
internal data class AgentToolObservation(
    val id: String,
    val nodes: List<AgentToolNode>,
    val capturedAtMillis: Long,
    val screenshotSize: AgentToolSize? = null,
    val screenshot: ModelImage? = null,
    val fingerprintNodes: List<AgentToolNode> = nodes,
)