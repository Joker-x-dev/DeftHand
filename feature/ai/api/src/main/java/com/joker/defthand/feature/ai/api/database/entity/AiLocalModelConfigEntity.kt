package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 端侧模型个性化设置表。
 *
 * 存用户对某个端侧模型自行调整的推理参数（后端/记忆长度/采样），按模型 id 索引；
 * 未设置时使用后端默认值（见 `ai_local_model`）。
 *
 * @param modelId 模型标识（同本地目录名）
 * @param backend 推理后端：GPU / CPU
 * @param maxNumTokens 上下文长度（记忆长度）
 * @param topK 采样 Top-K
 * @param topP 采样 Top-P
 * @param temperature 采样温度
 * @param enableSpeculativeDecoding 是否启用投机解码
 * @param recognitionMode 识别模式枚举名
 * @param thinkingEnabled 是否请求模型输出思考过程
 * @param thinkingBudget 思考预算（token）
 * @author Joker.X
 */
@Entity(tableName = "ai_local_model_config")
data class AiLocalModelConfigEntity(
    @PrimaryKey
    val modelId: String,
    val backend: String,
    val maxNumTokens: Int,
    val topK: Int,
    val topP: Float,
    val temperature: Float,
    val enableSpeculativeDecoding: Boolean,
    val recognitionMode: String,
    @ColumnInfo(defaultValue = "0")
    val thinkingEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "2048")
    val thinkingBudget: Int = 2048,
)
