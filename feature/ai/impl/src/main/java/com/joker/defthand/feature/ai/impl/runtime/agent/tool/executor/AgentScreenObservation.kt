package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage

/**
 * 一次屏幕观察请求。
 *
 * 由 `observe_screen` 工具参数解析而来：[maxNodes] 已按合法范围裁剪，
 * 采集实现可以直接作为节点上限使用。
 *
 * @param includeScreenshot 是否采集并编码截图
 * @param includeUiTree 是否采集 UI 节点列表
 * @param maxNodes 节点数上限
 * @author Joker.X
 */
internal data class AgentScreenObservationRequest(
    val includeScreenshot: Boolean,
    val includeUiTree: Boolean,
    val maxNodes: Int,
    /** 强制按节点模式采集；关键词查找不能因为视觉优先设置而丢失节点。 */
    val forceUiTree: Boolean = false,
)

/**
 * 屏幕观察采集结果。
 *
 * 采集实现只负责读取界面并返回纯数据，成功与三类失败分别由独立分支表达，
 * 让 `observe_screen` 执行器能对「无障碍未连接」「窗口不可读」「采集过程失败」
 * 给出不同的结构化原因码，而不是让模型从空结果里猜测原因。
 *
 * @author Joker.X
 */
internal sealed interface AgentScreenCapture {

    /**
     * 已采集到界面内容。
     *
     * @param packageName 前台应用包名，读不到窗口时为空字符串
     * @param nodes 已裁剪到请求上限的节点列表，编号从 1 连续排列
     * @param ocrText OCR 识别到的文字，按行拼接；未触发识别时为空
     * @param image 编码后的截图附件，未请求截图或编码失败时为 null
     * @param screenshotSize 附图的像素尺寸，无附图时为 null
     * @param screenSize 当前屏幕的像素尺寸，读取失败时为 null
     * @param truncated 是否因节点上限而截断
     * @param fingerprintNodes 仅由无障碍节点树产生的节点子集，用于与执行期实时采集比对界面变化；
     *   与 [nodes] 分离，避免 OCR 融合节点让界面指纹恒不相等
     * @author Joker.X
     */
    data class Captured(
        val packageName: String,
        val nodes: List<AgentToolNode>,
        val ocrText: String? = null,
        val image: ModelImage? = null,
        val screenshotSize: AgentToolSize? = null,
        val screenSize: AgentToolSize? = null,
        val truncated: Boolean = false,
        val fingerprintNodes: List<AgentToolNode> = nodes,
    ) : AgentScreenCapture

    /** 无障碍服务未连接。 */
    data object AccessibilityUnavailable : AgentScreenCapture

    /** 无障碍服务已连接，但当前窗口不可读。 */
    data object WindowUnreadable : AgentScreenCapture

    /** 采集过程抛出异常，无法得到界面内容。 */
    data object CaptureFailed : AgentScreenCapture
}

/**
 * 屏幕观察数据来源。
 *
 * 执行器只依赖本接口取得节点、OCR 文本与截图，生产实现委托 `runtime/perception` 的感知编排，
 * 单元测试使用假实现，使参数裁剪、结果格式与错误码判定可以脱离 Android 运行时验证。
 *
 * @author Joker.X
 */
internal interface AgentScreenObservationSource {

    /**
     * 无障碍通道是否已连接。
     *
     * @return 通道实例存在时为 true
     * @author Joker.X
     */
    fun accessibilityConnected(): Boolean

    /**
     * 采集当前界面。
     *
     * @param request 已裁剪的观察请求
     * @return 采集结果
     * @author Joker.X
     */
    suspend fun capture(request: AgentScreenObservationRequest): AgentScreenCapture
}
