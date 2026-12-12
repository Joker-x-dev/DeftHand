package com.joker.defthand.feature.ai.api.model

/**
 * Agent 执行步骤事件。
 *
 * 面向调试展示，携带本步的界面信息、模型原始输出、解析出的动作与执行结果，
 * 便于在运行中和结束后回看每一步到底发生了什么。
 *
 * @param step 第几步，从 1 开始
 * @param planIndex 本步对应的计划步骤序号，未标注时为 0
 * @param foregroundPackage 本步观察时的前台应用包名
 * @param elementCount 本步观察到的元素数量
 * @param modelOutput 模型原始输出
 * @param actionDescription 解析出的动作描述
 * @param result 执行结果说明
 * @param success 是否成功
 * @param source 本步目标来源：NODE / OCR / COORD（供转换为录制/规则判定）
 * @param startX 目标归一化起点横坐标（0..1，录制用）
 * @param startY 目标归一化起点纵坐标
 * @param endX 目标归一化终点横坐标（滑动用）
 * @param endY 目标归一化终点纵坐标（滑动用）
 * @param selector 节点选择器（仅节点来源，规则用）
 * @param inputText 输入文本（输入动作用）
 * @param settleMs 本步执行后的界面稳定时间（转换时当 delayMs 用）
 * @param modelMs 本步模型思考耗时
 * @param actionMs 本步动作执行耗时
 * @param screenshot 本步观察到的画面，供执行过程回看
 * @author Joker.X
 */
data class AiStepEvent(
    val step: Int,
    val planIndex: Int,
    val foregroundPackage: String,
    val elementCount: Int,
    val modelOutput: String,
    val actionDescription: String,
    val result: String,
    val success: Boolean,
    val source: String = "",
    val startX: Float = 0f,
    val startY: Float = 0f,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val selector: String? = null,
    val inputText: String = "",
    val settleMs: Long = 0L,
    /** 本步模型思考耗时（含重试与压缩）。 */
    val modelMs: Long = 0L,
    /** 本步动作执行耗时。 */
    val actionMs: Long = 0L,
    /** 本步模型调用的输入 Token，未上报时为 0。 */
    val inputTokens: Int = 0,
    /** 本步模型调用的输出 Token，未上报时为 0。 */
    val outputTokens: Int = 0,
    /** 本步模型调用命中缓存的输入 Token，未上报时为 0。 */
    val cachedTokens: Int = 0,
    /** 本步观察到的原始画面；无截图时为空。 */
    val screenshot: android.graphics.Bitmap? = null,
)

/**
 * Agent 运行结果。
 *
 * @author Joker.X
 */
sealed interface AiRunResult {

    /**
     * 任务完成。
     *
     * @param summary 完成说明
     * @author Joker.X
     */
    data class Done(val summary: String) : AiRunResult

    /**
     * 任务失败。
     *
     * @param reason 失败原因
     * @author Joker.X
     */
    data class Failed(val reason: String) : AiRunResult
}