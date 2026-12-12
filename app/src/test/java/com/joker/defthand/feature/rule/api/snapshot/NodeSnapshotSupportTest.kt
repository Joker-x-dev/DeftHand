package com.joker.defthand.feature.rule.api.snapshot

import com.joker.defthand.database.AppDatabaseMigrations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/**
 * 快照 JSON 编解码与数据库迁移测试。
 *
 * 快照以 JSON 落库，编解码必须无损；数据库版本提升必须同时提供迁移，
 * 否则破坏性迁移兜底会清空整库（订阅索引表被清空会让订阅列表变空）。
 *
 * @author Joker.X
 */
class NodeSnapshotSupportTest {

    /**
     * 期望的数据库版本。
     *
     * Room 的 `@Database` 注解不保留到运行期，无法反射读取版本号，因此这里与
     * `AppDatabase.version` 手工保持一致：提升数据库版本时必须同时改这里并补迁移，
     * 否则本用例会失败提醒。
     */
    private val expectedDatabaseVersion = 3


    @Test
    fun snapshotRoundTripsThroughJson() {
        val tree = sampleTree()

        val encoded = NodeSnapshotJson.encode(tree)
        val decoded = assertNotNull(NodeSnapshotJson.decode(encoded))

        // 节点使用引用相等表达身份，因此往返比较用再次编码后的文本
        assertEquals(encoded, NodeSnapshotJson.encode(decoded))
        assertEquals(3, decoded.flatten().size)
        assertEquals("Title", decoded.children.first().attributes["text"])
        // 父链在解码后必须重新挂接，否则 parent / index / depth 全部失效
        assertEquals(decoded, decoded.children.first().parent)
        assertEquals(1, NodeSnapshotAdapter.getAttr(decoded.children.last(), "index"))
        assertEquals(1, decoded.children.first().depthOf())
    }

    @Test
    fun emptyOrBrokenJsonDecodesToNull() {
        assertNull(NodeSnapshotJson.decode(null))
        assertNull(NodeSnapshotJson.decode(""))
        assertNull(NodeSnapshotJson.decode("  "))
        assertNull(NodeSnapshotJson.decode("{ not json }"))
    }

    @Test
    fun encodedJsonOmitsEmptyFields() {
        val encoded = NodeSnapshotJson.encode(NodeSnapshot(name = "View"))

        // 紧凑输出且省略空字段：快照可达数百节点，体积直接影响数据库行大小
        assertFalse(encoded.contains("\n"))
        assertFalse(encoded.contains("null"))
    }

    @Test
    fun everyVersionBeforeCurrentHasMigration() {
        val covered = AppDatabaseMigrations.map { it.startVersion to it.endVersion }.toSet()
        val missing = (2 until expectedDatabaseVersion)
            .filterNot { version -> (version to version + 1) in covered }

        assertEquals(
            emptyList(),
            missing,
            "版本提升必须提供迁移：只提升版本号会触发破坏性迁移并清空订阅索引表",
        )
    }

    @Test
    fun realSelectorCorpusIsSafeToMatchAgainstSnapshot() {
        // 整份语料跑一遍：适配器必须在选择器语言的整个语法面上都不崩
        val selectors = readCorpus()
        val tree = sampleTree()

        // 语料全部是真实订阅里可用的选择器，因此解析阶段必须一条都不判非法；
        // 命中与否取决于示例快照的结构，这里只关心整份语料能在适配器上跑完而不崩。
        val invalid = selectors.filter { source -> NodeSnapshotMatcher.match(tree, source).selectorInvalid }

        assertTrue(selectors.size > 1000, "语料应包含足够样本")
        assertEquals(emptyList(), invalid.take(5), "真实语料不应被判为非法选择器")
    }

    /**
     * 读取真实选择器语料。
     *
     * @return 选择器文本列表
     * @author Joker.X
     */
    private fun readCorpus(): List<String> {
        val stream = checkNotNull(
            NodeSnapshotSupportTest::class.java.getResourceAsStream("/gkd-selectors.json"),
        ) { "缺少选择器语料 gkd-selectors.json" }
        val text = stream.bufferedReader().use { it.readText() }
        return Json.decodeFromString(text)
    }

    /**
     * 构造示例快照。
     *
     * @return 根节点
     * @author Joker.X
     */
    private fun sampleTree(): NodeSnapshot = NodeSnapshot(
        name = "android.widget.FrameLayout",
        attributes = mapOf("id" to "root", "width" to "1080"),
        children = listOf(
            NodeSnapshot(
                name = "android.widget.TextView",
                attributes = mapOf("text" to "Title", "id" to "android:id/title"),
            ),
            NodeSnapshot(
                name = "android.widget.Button",
                attributes = mapOf("text" to "Confirm", "clickable" to "true"),
            ),
        ),
    )
}
