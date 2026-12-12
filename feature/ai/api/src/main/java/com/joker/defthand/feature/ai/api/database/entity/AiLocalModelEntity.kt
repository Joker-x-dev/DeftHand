package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 端侧本地模型表。
 *
 * 保存用户主动下载或手动导入的模型，是「本地模型」的唯一事实来源；
 * 后端返回的可下载清单只走网络，不落库。字段足以离线重建运行时模型描述。
 *
 * @param id 唯一标识（同模型目录名或导入文件名）
 * @param displayName 展示名称
 * @param modelId HuggingFace 仓库标识，导入模型为空
 * @param fileName 模型文件名
 * @param commitHash 固定版本提交哈希，导入模型为空
 * @param sizeBytes 模型文件大小（字节）
 * @param minRamGb 建议最低设备内存（GB）
 * @param supportVision 是否支持图片输入
 * @param supportAudio 是否支持音频输入
 * @param description 模型说明
 * @param downloadUrl 下载地址，导入模型为空
 * @param maxContextLength 模型最大上下文长度
 * @param defaultMaxTokens 默认记忆长度
 * @param defaultTopK 默认 Top-K
 * @param defaultTopP 默认 Top-P
 * @param defaultTemperature 默认温度
 * @param accelerators 后端候选，逗号分隔，如 "gpu,cpu"
 * @param visionAccelerator 视觉编码器后端
 * @param speculativeDecoding 是否支持投机解码
 * @param supportThinking 是否支持思考过程
 * @param supportAgent 是否支持 Agent 工具调用
 * @param imported 是否为本地导入的模型
 * @param downloadedAt 记录写入时间戳（毫秒）
 * @author Joker.X
 */
@Entity(tableName = "ai_local_model")
data class AiLocalModelEntity(
    @PrimaryKey
    val id: String,
    val displayName: String,
    val modelId: String,
    val fileName: String,
    val commitHash: String,
    val sizeBytes: Long,
    val minRamGb: Int,
    val supportVision: Boolean,
    val supportAudio: Boolean,
    val description: String,
    val downloadUrl: String?,
    val maxContextLength: Int,
    val defaultMaxTokens: Int,
    val defaultTopK: Int,
    val defaultTopP: Float,
    val defaultTemperature: Float,
    val accelerators: String,
    val visionAccelerator: String?,
    val speculativeDecoding: Boolean,
    @ColumnInfo(defaultValue = "0")
    val supportThinking: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val supportAgent: Boolean = false,
    val imported: Boolean,
    val downloadedAt: Long,
)
