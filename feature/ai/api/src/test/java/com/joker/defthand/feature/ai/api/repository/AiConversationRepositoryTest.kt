package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.AiConversationDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiMessageDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiStepDataSourceImpl
import com.joker.defthand.feature.ai.api.database.dao.AiConversationDao
import com.joker.defthand.feature.ai.api.database.dao.AiMessageDao
import com.joker.defthand.feature.ai.api.database.dao.AiStepDao
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 会话仓库的读写语义测试。
 *
 * 会话元信息仓库与消息转录仓库共享同一份内存数据源：顺序号分配、标题兜底、尾部替换、删除级联
 * 与列表投影映射都发生在仓库层。测试在 DAO 层用内存假实现替换 Room，截图存储落在临时目录，
 * 只验证仓库自身的编排逻辑，不启动 Android 设备也不依赖 Room。
 *
 * @author Joker.X
 */
class AiConversationRepositoryTest {

    /** 内存消息 DAO。 */
    private val messageDao = FakeMessageDao()

    /** 内存会话 DAO，列表投影由消息表快照按 SQL 口径复刻。 */
    private val conversationDao = FakeConversationDao(messageDao)

    /** 截图临时根目录。 */
    private val filesDir: File = Files.createTempDirectory("ai-chat-test").toFile()

    /** 步骤数据源，使用假 DAO 包装。 */
    private val stepDataSource = AiStepDataSourceImpl(FakeStepDao())

    /** 截图数据源，文件落在临时目录内。 */
    private val imageStore = FakeImageDataSource(filesDir)

    /** 会话数据源，两个仓库共享同一份内存表。 */
    private val conversationDataSource = AiConversationDataSourceImpl(conversationDao)

    /** 消息数据源，两个仓库共享同一份内存表。 */
    private val messageDataSource = AiMessageDataSourceImpl(messageDao)

    /** 会话与消息共用的写入互斥锁。 */
    private val writeLock = AiConversationWriteLock()

    /** 被测会话元信息仓库。 */
    private val conversations = AiConversationRepository(
        conversationDataSource = conversationDataSource,
        messageDataSource = messageDataSource,
        imageStore = imageStore,
        writeLock = writeLock,
    )

    /** 被测消息与转录仓库。 */
    private val messageRepository = AiConversationMessageRepository(
        messageDataSource = messageDataSource,
        conversationDataSource = conversationDataSource,
        aiStepDataSource = stepDataSource,
        imageStore = imageStore,
        writeLock = writeLock,
    )

    /**
     * 空库时读取会话与消息都返回空集合，不抛异常。
     */
    @Test
    fun emptyDatabaseReadsAsEmpty() = runBlocking {
        assertTrue(conversations.listConversations().isEmpty())
        assertTrue(conversations.observeConversations().first().isEmpty())
        assertTrue(messageRepository.messages("missing").isEmpty())
        assertTrue(messageRepository.observeMessages("missing").first().isEmpty())
        assertEquals(0, messageRepository.messageCount("missing"))
        assertEquals(0, messageRepository.nextSortIndex("missing"))
        assertNull(conversations.findConversation("missing"))
        assertNull(messageRepository.findMessage("missing"))
    }

    /**
     * 新建会话写入占位标题并返回互不相同的标识。
     */
    @Test
    fun createConversationWritesUniqueId() = runBlocking {
        val first = conversations.createConversation()
        val second = conversations.createConversation("自定义标题")

        assertNotEquals(first, second)
        assertTrue(first.isNotBlank())

        val savedFirst = assertNotNull(conversationDao.rows[first])
        assertEquals("新对话", savedFirst.title)
        assertEquals(AiChatConversationStatus.IDLE.value, savedFirst.status)
        val savedSecond = assertNotNull(conversationDao.rows[second])
        assertEquals("自定义标题", savedSecond.title)
        assertEquals(2, conversationDao.rows.size)
    }

    /**
     * 分支会话记录来源标识，空来源按普通会话处理。
     */
    @Test
    fun createConversationRecordsParentId() = runBlocking {
        val source = conversations.createConversation("原会话")
        val branch = conversations.createConversation("分支会话", parentConversationId = source)
        val blankSource = conversations.createConversation("空来源", parentConversationId = "  ")

        val savedBranch = assertNotNull(conversationDao.rows[branch])
        assertEquals(source, savedBranch.parentConversationId)
        assertNull(assertNotNull(conversationDao.rows[blankSource]).parentConversationId)
        val models = conversations.listConversations()
        assertEquals(source, models.first { it.id == branch }.parentConversationId)
        assertNull(models.first { it.id == blankSource }.parentConversationId)
    }

    /**
     * 空库时新建会话，非空时直接返回最近更新的会话。
     */
    @Test
    fun ensureConversationCreatesOnlyWhenEmpty() = runBlocking {
        val created = conversations.ensureConversation()
        val again = conversations.ensureConversation()

        assertEquals(created, again)
        assertEquals(1, conversationDao.rows.size)

        val second = conversations.createConversation("另一个会话")
        val third = conversations.ensureConversation()

        // 两次创建可能落在同一毫秒，最近更新相同时按标识升序取，结果只能是已有会话之一。
        assertTrue(third == created || third == second)
        assertEquals(2, conversationDao.rows.size)
    }

    /**
     * 用户输入落库后可直接读回，字段与顺序号一致。
     */
    @Test
    fun appendUserMessageReadsBackConsistently() = runBlocking {
        val conversationId = conversations.createConversation()

        val id = messageRepository.appendUserMessage(conversationId, "打开蓝牙")

        val rows = messageRepository.messages(conversationId)
        assertEquals(1, rows.size)
        val row = rows.single()
        assertEquals(id, row.id)
        assertEquals(AiMessageTypes.USER, row.type)
        assertEquals("打开蓝牙", row.content)
        assertEquals(0, row.sortIndex)
        assertEquals(AiMessageStatuses.DONE, row.status)
        assertEquals(1, messageRepository.messageCount(conversationId))
    }

    /**
     * 首条用户输入替换占位标题，并截断到标题长度上限。
     */
    @Test
    fun firstUserMessageGeneratesConversationTitle() = runBlocking {
        val conversationId = conversations.createConversation()

        messageRepository.appendUserMessage(conversationId, "  第一行说明  \n第二行")

        assertEquals("第一行说明", conversationDao.rows.getValue(conversationId).title)
    }

    /**
     * 用户无法修改的标题不会被首条消息覆盖。
     */
    @Test
    fun explicitConversationTitleIsKept() = runBlocking {
        val conversationId = conversations.createConversation("固定标题")

        messageRepository.appendUserMessage(conversationId, "随便说点什么")

        assertEquals("固定标题", conversationDao.rows.getValue(conversationId).title)
    }

    /**
     * 同一会话的消息按写入顺序返回，顺序号连续递增。
     */
    @Test
    fun messagesReturnInWriteOrder() = runBlocking {
        val conversationId = conversations.createConversation()

        messageRepository.appendUserMessage(conversationId, "第一个")
        messageRepository.appendAssistantMessage(conversationId, "第二个")
        messageRepository.appendSystemNotice(conversationId, "plan", "第三个")

        val rows = messageRepository.messages(conversationId)
        assertEquals(listOf(0, 1, 2), rows.map { it.sortIndex })
        assertEquals(
            listOf(AiMessageTypes.USER, AiMessageTypes.ASSISTANT, AiMessageTypes.SYSTEM_NOTICE),
            rows.map { it.type },
        )
        assertEquals(listOf("第一个", "第二个", "plan"), rows.map { it.content })
        assertEquals("第三个", rows.last().resultSummary)
    }

    /**
     * 批量替换尾部时覆盖写入，多余行被删除。
     */
    @Test
    fun replaceTranscriptOverwritesAndTrimsTail() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "历史消息")
        val fromSortIndex = messageRepository.nextSortIndex(conversationId)
        assertEquals(1, fromSortIndex)

        val firstRun = listOf(
            row(conversationId, fromSortIndex, AiMessageTypes.USER, "本轮提问"),
            row(conversationId, fromSortIndex + 1, AiMessageTypes.ASSISTANT, "本轮回答"),
        )
        messageRepository.replaceTranscript(conversationId, fromSortIndex, firstRun)
        assertEquals(3, messageRepository.messages(conversationId).size)

        // 第二轮同步只剩一条助手消息：范围内的多余行必须被清掉。
        messageRepository.replaceTranscript(
            conversationId = conversationId,
            fromSortIndex = fromSortIndex,
            rows = listOf(
                row(
                    conversationId = conversationId,
                    sortIndex = fromSortIndex,
                    type = AiMessageTypes.ASSISTANT,
                    content = "只有回答",
                ),
            ),
        )

        val rows = messageRepository.messages(conversationId)
        assertEquals(2, rows.size)
        assertEquals("历史消息", rows.first().content)
        assertEquals("只有回答", rows.last().content)
    }

    /**
     * 读取历史消息时把行还原为对话消息模型。
     */
    @Test
    fun conversationMessagesMapProtocolFields() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "你好")

        val messages = messageRepository.conversationMessages(conversationId)

        assertEquals(1, messages.size)
        assertEquals("user", messages.single().role)
        assertEquals("你好", messages.single().content)
        assertEquals(messages.single().messageId, messageRepository.messages(conversationId).single().id)
    }

    /**
     * 删除会话时同一会话的消息一并删除，其他会话不受影响。
     */
    @Test
    fun deleteConversationCascadesMessages() = runBlocking {
        val first = conversations.createConversation()
        val second = conversations.createConversation()
        messageRepository.appendUserMessage(first, "第一段")
        messageRepository.appendAssistantMessage(first, "回答一")
        messageRepository.appendUserMessage(second, "第二段")

        conversations.delete(first)

        assertTrue(messageRepository.messages(first).isEmpty())
        assertNull(conversationDao.rows[first])
        assertEquals(1, messageRepository.messages(second).size)
        assertNotNull(conversationDao.rows[second])
        Unit
    }

    /**
     * 回退删除指定顺序号起的消息，之前的消息保留。
     */
    @Test
    fun rewindToDeletesTail() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "第一轮")
        messageRepository.appendAssistantMessage(conversationId, "回答一")
        messageRepository.appendUserMessage(conversationId, "第二轮")

        messageRepository.rewindTo(conversationId, 1)

        val rows = messageRepository.messages(conversationId)
        assertEquals(1, rows.size)
        assertEquals("第一轮", rows.single().content)
    }

    /**
     * 按用户轮次回退时删除该轮及其后的全部消息。
     */
    @Test
    fun rewindToUserTurnDeletesFromThatTurn() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "第一轮")
        messageRepository.appendAssistantMessage(conversationId, "回答一")
        messageRepository.appendUserMessage(conversationId, "第二轮")
        messageRepository.appendAssistantMessage(conversationId, "回答二")

        val removed = messageRepository.rewindToUserTurn(conversationId, 1)

        assertTrue(removed)
        assertEquals(
            listOf("第一轮", "回答一"),
            messageRepository.messages(conversationId).map { it.content },
        )
    }

    /**
     * 轮次序号越界时不产生删除。
     */
    @Test
    fun rewindToMissingUserTurnDoesNothing() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "唯一一轮")

        assertTrue(!messageRepository.rewindToUserTurn(conversationId, 5))
        assertTrue(!messageRepository.rewindToUserTurn(conversationId, -1))
        assertEquals(1, messageRepository.messages(conversationId).size)
    }

    /**
     * 会话列表按投影读取：预览取最后一条消息，条数为消息总数。
     */
    @Test
    fun conversationListComputesPreviewAndCount() = runBlocking {
        val conversationId = conversations.createConversation()
        messageRepository.appendUserMessage(conversationId, "帮我查一下明天的天气")
        messageRepository.appendAssistantMessage(conversationId, "明天多云\n气温 18 度")

        val conversation = assertNotNull(conversations.findConversation(conversationId))

        assertEquals(2, conversation.messageCount)
        assertEquals("明天多云 气温 18 度", conversation.preview)
    }

    /**
     * 置顶会话排在未置顶会话之前。
     */
    @Test
    fun pinnedConversationSortsFirst() = runBlocking {
        val older = conversations.createConversation("旧会话")
        val newer = conversations.createConversation("新会话")
        conversations.setPinned(older, true)

        val ids = conversations.listConversations().map { it.id }

        assertEquals(listOf(older, newer), ids)
    }

    /**
     * 中断收口把仍在流式的消息标记为失败，已结束的消息保持不变。
     */
    @Test
    fun failStreamingMessagesOnlyTouchesStreaming() = runBlocking {
        val conversationId = conversations.createConversation()
        val streamingId = messageRepository.beginAssistantMessage(conversationId)
        val doneId = messageRepository.appendAssistantMessage(conversationId, "已结束")

        messageRepository.failStreamingMessages(conversationId)

        assertEquals(AiMessageStatuses.FAILED, messageRepository.findMessage(streamingId)?.status)
        assertEquals(AiMessageStatuses.DONE, messageRepository.findMessage(doneId)?.status)
    }

    /**
     * 清空全部会话时消息一并清空。
     */
    @Test
    fun clearAllRemovesEverything() = runBlocking {
        val first = conversations.createConversation()
        val second = conversations.createConversation()
        messageRepository.appendUserMessage(first, "一")
        messageRepository.appendUserMessage(second, "二")

        conversations.clearAll()

        assertTrue(conversations.listConversations().isEmpty())
        assertTrue(messageRepository.messages(first).isEmpty())
        assertTrue(messageRepository.messages(second).isEmpty())
        assertEquals(0, messageDao.rows.size)
    }

    /**
     * 构造一条消息行，顺序号由调用方指定。
     *
     * @param conversationId 会话标识
     * @param sortIndex 顺序号
     * @param type 消息类型
     * @param content 正文
     * @return 消息行
     * @author Joker.X
     */
    private fun row(
        conversationId: String,
        sortIndex: Int,
        type: String,
        content: String,
    ): AiMessageEntity = AiMessageEntity(
        id = conversationId + "#" + sortIndex,
        conversationId = conversationId,
        sortIndex = sortIndex,
        type = type,
        content = content,
        createdAt = 1L,
    )
}

/**
 * 内存会话 DAO。
 *
 * 复刻仓库用到的查询与更新语义；列表投影按真实 SQL 的口径用消息快照计算，
 * 不涉及 SQL 与线程调度。
 *
 * @param messages 消息行来源，用于计算预览与条数
 * @author Joker.X
 */
private class FakeConversationDao(
    private val messages: FakeMessageDao,
) : AiConversationDao {

    /** 会话表快照。 */
    val rows = linkedMapOf<String, AiConversationEntity>()

    override fun observeIndex(): Flow<List<AiConversationIndexRow>> = flowOf(indexRowsInternal())

    override suspend fun indexRows(): List<AiConversationIndexRow> = indexRowsInternal()

    override suspend fun indexRow(id: String): AiConversationIndexRow? =
        indexRowsInternal().firstOrNull { it.id == id }

    override suspend fun findById(id: String): AiConversationEntity? = rows[id]

    override suspend fun latest(): AiConversationEntity? =
        rows.values.sortedWith(compareByDescending<AiConversationEntity> { it.updatedAt }.thenBy { it.id })
            .firstOrNull()

    override suspend fun upsert(entity: AiConversationEntity) {
        rows[entity.id] = entity
    }

    override suspend fun updateTitle(id: String, title: String) {
        rows[id]?.let { rows[id] = it.copy(title = title) }
    }

    override suspend fun updateUpdatedAt(id: String, updatedAt: Long) {
        rows[id]?.let { rows[id] = it.copy(updatedAt = updatedAt) }
    }

    override suspend fun updateStatus(id: String, status: Int, updatedAt: Long) {
        rows[id]?.let { rows[id] = it.copy(status = status, updatedAt = updatedAt) }
    }

    override suspend fun updatePinned(id: String, pinnedAt: Long?) {
        rows[id]?.let { rows[id] = it.copy(pinnedAt = pinnedAt) }
    }

    override suspend fun deleteById(id: String) {
        rows.remove(id)
    }

    override suspend fun deleteAll() {
        rows.clear()
    }

    override suspend fun count(): Int = rows.size

    /**
     * 按列表 SQL 口径生成投影：预览取最后一条消息，条数按会话统计，置顶优先。
     *
     * @return 会话列表投影
     * @author Joker.X
     */
    private fun indexRowsInternal(): List<AiConversationIndexRow> = rows.values
        .sortedWith(
            compareBy<AiConversationEntity> { row -> if (row.pinnedAt == null) 1 else 0 }
                .thenByDescending { row -> row.pinnedAt ?: 0L }
                .thenByDescending { row -> row.updatedAt },
        )
        .map { row ->
            val conversationMessages = messages.rows.values
                .filter { message -> message.conversationId == row.id }
                .sortedBy { message -> message.sortIndex }
            val last = conversationMessages.lastOrNull()
            AiConversationIndexRow(
                id = row.id,
                title = row.title,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
                pinnedAt = row.pinnedAt,
                parentConversationId = row.parentConversationId,
                status = row.status,
                messageCount = conversationMessages.size,
                preview = last?.let { message -> message.resultSummary ?: message.content },
            )
        }
}

/**
 * 内存消息 DAO。
 *
 * 顺序号由仓库决定，这里只按会话过滤并按主键保存；写入与尾部删除语义与真实 DAO 一致。
 *
 * @author Joker.X
 */
private class FakeMessageDao : AiMessageDao {

    /** 消息表快照。 */
    val rows = linkedMapOf<String, AiMessageEntity>()

    override fun observeByConversation(conversationId: String): Flow<List<AiMessageEntity>> =
        flowOf(rows.values.filter { it.conversationId == conversationId }.sortedBy { it.sortIndex })

    override suspend fun listByConversation(conversationId: String): List<AiMessageEntity> =
        rows.values.filter { it.conversationId == conversationId }.sortedBy { it.sortIndex }

    override suspend fun findById(id: String): AiMessageEntity? = rows[id]

    override suspend fun nextSortIndex(conversationId: String): Int =
        (rows.values.filter { it.conversationId == conversationId }.maxOfOrNull { it.sortIndex } ?: -1) + 1

    override suspend fun upsert(entity: AiMessageEntity) {
        // 与唯一索引一致的覆盖语义：同会话同顺序号只保留一行。
        rows.values
            .filter { row -> row.conversationId == entity.conversationId && row.sortIndex == entity.sortIndex }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
        rows[entity.id] = entity
    }

    override suspend fun upsertAll(entities: List<AiMessageEntity>) {
        entities.forEach { entity -> upsert(entity) }
    }

    override suspend fun updateContent(
        id: String,
        content: String,
        reasoningContent: String,
        status: String,
    ) {
        rows[id]?.let {
            rows[id] = it.copy(content = content, reasoningContent = reasoningContent, status = status)
        }
    }

    override suspend fun updateStatusByConversation(conversationId: String, from: String, to: String) {
        rows.values
            .filter { row -> row.conversationId == conversationId && row.status == from }
            .forEach { row -> rows[row.id] = row.copy(status = to) }
    }

    override suspend fun userSortIndex(conversationId: String, turnIndex: Int): Int? =
        rows.values
            .filter { row -> row.conversationId == conversationId && row.type == AiMessageTypes.USER }
            .sortedBy { row -> row.sortIndex }
            .getOrNull(turnIndex)
            ?.sortIndex

    override suspend fun deleteFromSortIndex(conversationId: String, fromSortIndex: Int) {
        rows.values
            .filter { row -> row.conversationId == conversationId && row.sortIndex >= fromSortIndex }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
    }

    override suspend fun deleteById(id: String) {
        rows.remove(id)
    }

    override suspend fun deleteByConversation(conversationId: String) {
        rows.values
            .filter { row -> row.conversationId == conversationId }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
    }

    override suspend fun deleteAll() {
        rows.clear()
    }

    override suspend fun countByConversation(conversationId: String): Int =
        rows.values.count { it.conversationId == conversationId }
}

/** 步骤 DAO 假实现，仓库在写入步骤时访问。 */
private class FakeStepDao : AiStepDao {

    /** 已写入的步骤记录。 */
    private val rows = mutableListOf<AiStepEntity>()

    override suspend fun insert(entity: AiStepEntity): Long {
        rows += entity
        return rows.size.toLong()
    }

    override fun queryBySession(sessionId: Long): Flow<List<AiStepEntity>> = flowOf(rows)

    override fun queryLatest(limit: Int): Flow<List<AiStepEntity>> = flowOf(rows.takeLast(limit))

    override suspend fun queryLatestByConversation(conversationId: String): List<AiStepEntity> = rows

    override suspend fun deleteOtherSessions(keepSessionId: Long) {
        rows.clear()
    }
}

/** 截图数据源假实现，文件落在临时目录内。 */
private class FakeImageDataSource(private val root: File) : AiImageDataSource {

    /** 会话截图目录，与真实存储保持同一层结构。 */
    private fun conversationDir(conversationId: String) = File(File(root, "ai"), conversationId)

    override suspend fun save(
        conversationId: String,
        messageId: String,
        bitmap: android.graphics.Bitmap,
    ): String? {
        val dir = conversationDir(conversationId).apply { mkdirs() }
        File(dir, messageId + ".png").writeBytes(byteArrayOf())
        return "ai/" + conversationId + "/" + messageId + ".png"
    }

    override suspend fun saveJpeg(
        conversationId: String,
        messageId: String,
        jpeg: ByteArray,
    ): String? {
        val dir = conversationDir(conversationId).apply { mkdirs() }
        File(dir, messageId + ".jpg").writeBytes(jpeg)
        return "ai/" + conversationId + "/" + messageId + ".jpg"
    }

    override fun resolve(path: String?): File? = path?.let { File(root, it) }

    override suspend fun deleteConversation(conversationId: String) {
        conversationDir(conversationId).deleteRecursively()
    }

    override suspend fun delete(path: String?) {
        path?.let { File(root, it).delete() }
    }

    override fun newId(): String = "img-" + System.nanoTime()
}
