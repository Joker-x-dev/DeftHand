package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 页面节点快照表
 *
 * 采集当前页面节点树与截图，用于回顾规则命中时的页面结构、排查选择器未命中的原因。
 * 只保留最近若干条，超出上限后按时间淘汰。
 *
 * @param id 自增主键
 * @param ctime 采集时间
 * @param appId 采集时的应用包名
 * @param activityId 采集时的界面名
 * @param nodeCount 节点数量
 * @param content 节点树文本，供快照审查页直接展示
 * @param nodeJson 全保真节点快照 JSON，用于离线用选择器试匹配；旧数据为空
 * @param imagePath 截图文件绝对路径，采集失败时为空
 * @author Joker.X
 */
@Entity(tableName = "rule_snapshot")
data class RuleSnapshotEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "ctime") val ctime: Long,
    @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "activity_id") val activityId: String? = null,
    @ColumnInfo(name = "node_count") val nodeCount: Int,
    @ColumnInfo(name = "content") val content: String,
    @ColumnInfo(name = "node_json") val nodeJson: String? = null,
    @ColumnInfo(name = "image_path") val imagePath: String? = null,
)
