package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * AI 执行步骤记录表。
 *
 * 记录每次运行时每一步的界面、动作与结果，供运行结束后回看与排查。
 *
 * @param id 自增主键
 * @param sessionId 运行会话标识（任务开始时间戳）
 * @param task 任务描述
 * @param step 步骤序号
 * @param planIndex 计划步骤序号
 * @param foregroundPackage 前台包名
 * @param elementCount 观察到的元素数量
 * @param action 动作描述
 * @param result 执行结果
 * @param success 是否成功
 * @param modelOutput 模型原始输出
 * @param tokens 估算输出 token（模型输出字符数 / 4）
 * @param source 目标来源：NODE / OCR / COORD
 * @param startX 目标归一化起点横坐标（0..1）
 * @param startY 目标归一化起点纵坐标
 * @param endX 目标归一化终点横坐标（滑动用）
 * @param endY 目标归一化终点纵坐标（滑动用）
 * @param selector 节点选择器（仅节点来源，规则用）
 * @param inputText 输入文本（输入动作用）
 * @param settleMs 执行后的界面稳定时间
 * @param createdAt 记录时间戳
 * @author Joker.X
 */
@Entity(tableName = "ai_steps")
data class AiStepEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    /** 步骤所属会话，用于在历史会话里回看与转换。 */
    val conversationId: String? = null,
    val task: String,
    val step: Int,
    val planIndex: Int,
    val foregroundPackage: String,
    val elementCount: Int,
    val action: String,
    val result: String,
    val success: Boolean,
    val modelOutput: String,
    val tokens: Int = 0,
    val source: String = "",
    val startX: Float = 0f,
    val startY: Float = 0f,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val selector: String? = null,
    val inputText: String = "",
    val settleMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)
