package com.joker.defthand.feature.rule.api.snapshot

import kotlinx.serialization.json.Json

/**
 * 快照节点的 JSON 编解码。
 *
 * 快照以 JSON 存入数据库列，采集与读取必须使用同一份配置，避免两处各写一套后逐渐不一致。
 * 采用紧凑输出并省略空字段：快照可达数百节点，体积直接影响数据库行大小。
 *
 * @author Joker.X
 */
object NodeSnapshotJson {

    /** 快照序列化器。 */
    private val json = Json {
        encodeDefaults = false
        explicitNulls = false
    }

    /**
     * 编码快照。
     *
     * @param node 快照根节点
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(node: NodeSnapshot): String = json.encodeToString(node)

    /**
     * 解码快照。
     *
     * @param text JSON 文本，为空表示旧格式快照
     * @return 快照根节点，文本为空或解析失败时返回 null
     * @author Joker.X
     */
    fun decode(text: String?): NodeSnapshot? {
        if (text.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<NodeSnapshot>(text) }.getOrNull()
    }
}
