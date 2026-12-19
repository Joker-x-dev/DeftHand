package com.joker.defthand.feature.ai.api.runtime

import android.graphics.Bitmap

/**
 * 自动化目标屏网关。
 *
 * 为语音操控等跨模块运行时提供虚拟屏小窗目标：创建独立虚拟屏、启动指定目标应用、注入输入、
 * 读取小窗画面并控制悬浮窗宿主。目标只能由当前会话绑定，创建失败时直接失败，不回退到主屏。
 *
 * @author Joker.X
 */
interface AutomationTargetGateway {

    /** 当前是否持有虚拟屏会话。 */
    val active: Boolean

    /** 当前虚拟屏屏号，未建屏时为无效值。 */
    val displayId: Int

    /** 当前虚拟屏逻辑宽度，未建屏时为 0。 */
    val displayWidth: Int

    /** 当前虚拟屏逻辑高度，未建屏时为 0。 */
    val displayHeight: Int

    /**
     * 建立独立虚拟屏并启动目标应用。
     *
     * 建屏、启动应用、可操作性切换与悬浮窗创建全部成功后才返回 true；
     * 任一步骤失败都会释放已创建资源，且不会切换到主屏。
     *
     * @param packageName 目标应用包名
     * @param operable 是否允许用户直接操作小窗内容
     * @return 目标准备完成时为 true
     */
    suspend fun acquireForApp(packageName: String, operable: Boolean): Boolean

    /** 释放虚拟屏会话、目标应用与悬浮窗。 */
    suspend fun release()

    /**
     * 设置小窗是否允许用户直接操作。
     *
     * @param operable 是否允许用户直接操作
     */
    fun setOperable(operable: Boolean)

    /**
     * 向虚拟屏注入一次点击。
     *
     * @param x 虚拟屏坐标横坐标
     * @param y 虚拟屏坐标纵坐标
     * @return 注入成功时为 true
     */
    suspend fun tap(x: Int, y: Int): Boolean

    /**
     * 向虚拟屏注入一次长按。
     *
     * @param x 虚拟屏坐标横坐标
     * @param y 虚拟屏坐标纵坐标
     * @return 注入成功时为 true
     */
    suspend fun longPress(x: Int, y: Int): Boolean

    /**
     * 向虚拟屏注入一次滑动。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param durationMs 滑动时长
     * @return 注入成功时为 true
     */
    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean

    /**
     * 向虚拟屏当前焦点输入文本。
     *
     * @param text 待输入文本
     * @return 注入成功时为 true
     */
    suspend fun inputText(text: String): Boolean

    /** 向虚拟屏注入一次返回键。 */
    suspend fun back(): Boolean

    /**
     * 向虚拟屏注入一次按键。
     *
     * @param key 协议按键名称
     * @return 注入成功时为 true
     */
    suspend fun pressKey(key: String): Boolean

    /**
     * 取一帧缩放后的小窗画面。
     *
     * 调用方负责回收返回的位图；每帧按最大边缩放，避免全尺寸复制。
     *
     * @param maxEdge 输出最大边长，正数
     * @return 小窗画面，尚无画面时为 null
     */
    fun latestFrameScaled(maxEdge: Int): Bitmap?
}
