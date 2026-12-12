package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * AI 模式运行参数表（单行）。
 *
 * 只保存与具体模型无关的运行参数，替代原 MMKV 存储；模型数据统一存于各自表。
 *
 * @param id 固定为 0 的单行主键
 * @param selectedCloudModelId 当前选中的云端模型标识
 * @param recognitionMode 识别模式枚举名
 * @param useLocalModel 是否使用端侧模型推理
 * @param selectedLocalModelId 当前选中的端侧模型标识
 * @param confirmPolicy 执行确认策略索引
 * @param elementLimit 单次感知最大元素数量
 * @author Joker.X
 */
@Entity(tableName = "ai_settings")
data class AiSettingsEntity(
    @PrimaryKey
    val id: Int = 0,
    val selectedCloudModelId: String,
    val recognitionMode: String,
    val useLocalModel: Boolean,
    val selectedLocalModelId: String,
    val confirmPolicy: Int,
    val elementLimit: Int,
)
