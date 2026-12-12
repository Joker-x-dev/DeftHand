package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 订阅表：记录订阅的元信息与来源。
 *
 * 订阅正文保存在应用私有目录的订阅文件中，本表只维护启用状态、排序和更新时间等索引信息。
 *
 * @param id 订阅 ID，与订阅文件中的 id 保持一致
 * @param enable 订阅是否参与规则匹配
 * @param enableUpdate 是否允许自动检查更新
 * @param updateUrl 订阅来源地址，文件导入的订阅为空
 * @param order 列表排序序号，数值越小越靠前
 * @param ctime 创建时间戳
 * @param mtime 最后修改时间戳
 * @author Joker.X
 */
@Entity(tableName = "rule_subs_items")
data class RuleSubsItemEntity(
    @PrimaryKey
    val id: Long,
    @ColumnInfo(name = "enable", defaultValue = "0")
    val enable: Boolean = false,
    @ColumnInfo(name = "enable_update", defaultValue = "1")
    val enableUpdate: Boolean = true,
    val updateUrl: String? = null,
    @ColumnInfo(name = "order")
    val order: Int = 0,
    @ColumnInfo(name = "ctime", defaultValue = "0")
    val ctime: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "mtime")
    val mtime: Long = System.currentTimeMillis(),
)
