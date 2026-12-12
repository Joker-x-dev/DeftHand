package com.joker.defthand.feature.ai.impl.runtime.perception

/**
 * 一次屏幕观察结果。
 *
 * 除元素表外，额外携带前台包名、界面签名与可选截图：包名用于展示和模型判断所处应用，
 * 签名用于检测连续多步界面无变化的卡死情况，截图供多模态模型直接查看界面。
 *
 * @param packageName 当前前台应用包名
 * @param elements 元素列表
 * @param table 元素表文本
 * @param signature 界面签名，用于无进展检测
 * @param imageBase64 可选的 JPEG 截图（Base64，无换行），仅视觉路径产生
 * @author Joker.X
 */
data class ScreenObservation(
    val packageName: String,
    val elements: List<ScreenElement>,
    val table: String,
    val signature: String,
    val imageBase64: String? = null,
    /** 本步观察到的原始画面，供执行过程回看；节点模式未截图时为空。 */
    val screenshot: android.graphics.Bitmap? = null,
)