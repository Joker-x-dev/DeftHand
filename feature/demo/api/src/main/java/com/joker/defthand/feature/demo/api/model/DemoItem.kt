package com.joker.defthand.feature.demo.api.model

/**
 * 示例记录。
 *
 * 仓库对外只暴露本模型，其他模块不感知 Room 表结构。
 *
 * @param id 记录主键
 * @param title 标题
 * @param description 说明
 * @param updatedAt 更新时间戳
 * @author Joker.X
 */
data class DemoItem(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val updatedAt: Long = 0L,
)
