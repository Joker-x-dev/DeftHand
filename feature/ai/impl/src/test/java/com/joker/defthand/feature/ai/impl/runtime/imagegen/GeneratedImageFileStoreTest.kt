package com.joker.defthand.feature.ai.impl.runtime.imagegen

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 生成图片文件存储与索引测试。
 *
 * 使用临时目录核对整批原子入库、回滚、索引恢复、删除、清空与容量统计。
 *
 * @author Joker.X
 */
class GeneratedImageFileStoreTest {

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 5, 6, 7)

    private fun newStore(): Pair<GeneratedImageFileStore, File> {
        val dir = Files.createTempDirectory("generated-image-store-test").toFile()
        dir.deleteOnExit()
        return GeneratedImageFileStore(dir) { bytes -> if (bytes.size > 5) 1024 to 768 else 512 to 512 } to dir
    }

    private fun input(bytes: ByteArray, mime: String = "image/png", prompt: String = "cat") =
        GeneratedImageBatchInput(bytes, mime, prompt, "gpt-image-2.6-flare", "openai_compatible")

    @Test
    fun savesBatchPublishesFilesAndIndexOnce() {
        val (store, dir) = newStore()
        val records = store.saveGeneratedImagesBatch(listOf(input(png), input(jpeg, "image/jpeg", "dog")), sessionKey = "conv-1")
        assertEquals(2, records.size)
        records.forEach { record ->
            assertTrue(File(record.filePath).isFile)
            assertTrue(store.isManagedFile(File(record.filePath)))
            assertEquals(1024, record.width)
            assertEquals(768, record.height)
        }
        assertTrue(records[0].filePath.endsWith(".png"))
        assertTrue(records[1].filePath.endsWith(".jpg"))
        assertEquals("image/jpeg", records[1].mimeType)
        assertTrue(records[0].id.startsWith("img_"))
        assertEquals(records.last().id, store.latestGeneratedId("conv-1"))
        assertTrue(File(dir, "index.json").isFile)
        assertEquals(0, dir.listFiles()!!.count { it.name.endsWith(".tmp") })
        val listed = store.listRecords()
        assertEquals(records.map { it.id }.toSet(), listed.map { it.id }.toSet())
        assertEquals((png.size + jpeg.size).toLong(), store.totalStorageBytes())
        // 重新打开同一目录可从索引恢复记录。
        val reopened = GeneratedImageFileStore(dir) { 1 to 1 }
        assertEquals(2, reopened.listRecords().size)
        assertNotNull(reopened.findById(records[0].id))
        assertNull(reopened.findById("missing"))
        assertEquals(png.size + jpeg.size, reopened.listRecords().sumOf { it.bytes }.toInt())
    }

    @Test
    fun rollbackRemovesStagedAndPublishedFilesWhenCommitFails() {
        val (store, dir) = newStore()
        var commits = 0
        assertFailsWith<IllegalStateException> {
            store.saveGeneratedImagesBatch(
                inputs = listOf(input(png), input(jpeg, "image/jpeg")),
                beforeCommit = {
                    commits += 1
                    if (commits == 2) throw IllegalStateException("cancelled")
                },
            )
        }
        assertEquals(0, store.listRecords().size)
        assertEquals(0, store.totalStorageBytes())
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".png") || it.name.endsWith(".jpg") || it.name.endsWith(".tmp") })
    }

    @Test
    fun rejectsPreCommitCancellationBeforePublishing() {
        val (store, _) = newStore()
        assertFailsWith<ImageGenCancelledException> {
            store.saveGeneratedImagesBatch(listOf(input(png)), beforeCommit = { throw ImageGenCancelledException() })
        }
        assertEquals(0, store.listRecords().size)
    }

    @Test
    fun deleteOnlyTouchesManagedFilesAndClearsIndex() {
        val (store, dir) = newStore()
        val outside = Files.createTempFile("outside", ".png").toFile()
        outside.writeBytes(png)
        assertFalse(store.isManagedFile(outside))
        assertFalse(store.deleteRecord(outside.absolutePath))
        assertTrue(outside.exists())
        assertFalse(store.isManagedFile(File(dir, "index.json")))
        val records = store.saveGeneratedImagesBatch(listOf(input(png), input(png)), sessionKey = "s")
        assertTrue(store.deleteRecord(records[0].filePath))
        assertFalse(File(records[0].filePath).exists())
        assertTrue(File(records[1].filePath).exists())
        assertEquals(listOf(records[1].id), store.listRecords().map { it.id })
        assertEquals(records[1].id, store.latestGeneratedId("s"))
        assertTrue(store.deleteRecord(records[1].filePath))
        assertNull(store.latestGeneratedId("s"))
        val cleared = store.clearAll()
        assertEquals(0, cleared)
        assertEquals(0, store.listRecords().size)
        assertEquals(0, store.totalStorageBytes())
        assertTrue(File(dir, "index.json").isFile)
    }

    @Test
    fun discoversOrphanImagesAndRecoversCorruptIndex() {
        val (store, dir) = newStore()
        val orphan = File(dir, "img_legacy.jpg")
        orphan.writeBytes(jpeg)
        val records = store.listRecords()
        assertEquals(1, records.size)
        assertEquals("img_legacy.jpg", records.single().filePath.substringAfterLast('/'))
        assertEquals("img_legacy", records.single().id)
        assertEquals("image/jpeg", records.single().mimeType)
        assertTrue(store.isManagedFile(orphan))
        listOf("index.json", "index.json.bak").forEach { name ->
            val f = File(dir, name)
            if (f.exists()) f.delete()
        }
        File(dir, "index.json").writeText("{broken")
        assertEquals(1, store.listRecords().size)
        val saved = store.saveGeneratedImagesBatch(listOf(input(png)))
        assertTrue(File(dir, "index.json.bak").isFile)
        assertEquals(2, store.listRecords().size)
        assertNotNull(store.findById(saved.single().id))
    }

    @Test
    fun keepsIndexBoundedToRecentRecords() {
        val (store, _) = newStore()
        repeat(GeneratedImageFileStore.MAX_INDEX_RECORDS + 3) { index ->
            store.saveGeneratedImagesBatch(listOf(input(png, prompt = "p" + index)))
        }
        val indexText = java.io.File(store.directory, "index.json").readText()
        val count = Regex("\"id\":\"img_").findAll(indexText).count()
        assertEquals(GeneratedImageFileStore.MAX_INDEX_RECORDS, count)
        // 索引裁剪不删除受管文件，历史记录仍可通过孤立文件扫描继续展示。
        assertEquals(GeneratedImageFileStore.MAX_INDEX_RECORDS + 3, store.listRecords().size)
    }
}