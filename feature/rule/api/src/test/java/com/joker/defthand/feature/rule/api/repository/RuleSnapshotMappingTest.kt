package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 验证数据库快照向编辑器与 AI 提供相同的节点树。 */
class RuleSnapshotMappingTest {
    /** 完整节点可读，旧版纯文本快照不得伪造节点。 */
    @Test
    fun preserveCapturedNodes() {
        val node = NodeSnapshot(attributes = mapOf("text" to "签到"))
        val row = RuleSnapshotEntity(id = 1, ctime = 1, appId = "test.app", nodeCount = 1,
            content = "节点摘要", nodeJson = NodeSnapshotJson.encode(node))
        assertEquals(node.attributes, row.toRow(emptyMap()).nodeSnapshot()?.attributes)
        assertNull(row.copy(nodeJson = null).toRow(emptyMap()).nodeSnapshot())
    }
}
