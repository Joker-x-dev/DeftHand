package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 云端模型表。
 *
 * 存用户自建的云端模型接口配置；与端侧模型清单表分开，字段互不相同。
 *
 * @param id 唯一标识
 * @param name 展示名称
 * @param baseUrl 接口地址
 * @param apiKey 接口密钥
 * @param model 模型名
 * @param format 接口协议
 * @param supportVision 是否支持图片输入
 * @param contextLength 上下文长度，0 表示自动或不限
 * @param maxOutput 最大输出 token，0 表示服务端默认
 * @param sort 排序权重，越小越靠前
 * @author Joker.X
 */
@Entity(tableName = "ai_cloud_model")
data class AiCloudModelEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val format: String,
    val supportVision: Boolean,
    val contextLength: Int,
    val maxOutput: Int,
    val sort: Int,
)
