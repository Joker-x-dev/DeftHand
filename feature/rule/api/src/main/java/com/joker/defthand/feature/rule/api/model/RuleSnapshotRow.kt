package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotJson

/**
 * 页面节点快照
 *
 * @param id 快照主键
 * @param ctime 采集时间
 * @param appId 应用包名
 * @param appName 应用名称
 * @param activityId 界面名
 * @param nodeCount 节点数量
 * @param content 节点树文本
 * @param nodeJson 全保真节点快照 JSON，为空表示旧格式快照
 * @param imagePath 截图文件绝对路径，采集失败时为空
 * @author Joker.X
 */
data class RuleSnapshotRow(
    val id: Long,
    val ctime: Long,
    val appId: String,
    val appName: String,
    val activityId: String?,
    val nodeCount: Int,
    val content: String,
    val nodeJson: String? = null,
    val imagePath: String?,
) {

    /**
     * 解析快照的全保真节点树。
     *
     * @return 快照根节点，旧格式快照或解析失败时返回 null
     * @author Joker.X
     */
    fun nodeSnapshot(): NodeSnapshot? = NodeSnapshotJson.decode(nodeJson)
}
