package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.AiConversationDataSource
import com.joker.defthand.feature.ai.api.database.AiMessageDataSource
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import com.joker.defthand.feature.ai.api.model.AiConversation
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock

/**
 * 会话元信息仓库。
 *
 * 负责会话条目的观察与列举、创建、重命名、置顶、运行状态、删除与清空，并在删除和清空时级联
 * 清理消息行与会话截图。消息与转录的观察、写入、整体替换与轮次回退见
 * [AiConversationMessageRepository]，两个仓库共享 [AiConversationWriteLock]，保证会话级
 * 写操作不会与消息写入交错。
 *
 * @param conversationDataSource 会话数据源
 * @param messageDataSource 消息数据源，仅用于删除会话时的消息级联
 * @param imageStore 会话截图仓库
 * @param writeLock 会话与消息共用的写入互斥锁
 * @author Joker.X
 */
@Singleton
class AiConversationRepository @Inject constructor(
    private val conversationDataSource: AiConversationDataSource,
    private val messageDataSource: AiMessageDataSource,
    private val imageStore: AiImageDataSource,
    private val writeLock: AiConversationWriteLock,
) {

    /**
     * 观察会话列表，置顶优先、其余按更新时间倒序。
     *
     * @return 会话列表流
     * @author Joker.X
     */
    fun observeConversations(): Flow<List<AiConversation>> =
        conversationDataSource.observeIndex().map { rows -> rows.map { it.toModel() } }

    /**
     * 读取会话列表快照。
     *
     * @return 会话列表
     * @author Joker.X
     */
    suspend fun listConversations(): List<AiConversation> =
        conversationDataSource.indexRows().map { it.toModel() }

    /**
     * 读取单个会话。
     *
     * @param id 会话标识
     * @return 会话，不存在时为 null
     * @author Joker.X
     */
    suspend fun findConversation(id: String): AiConversation? =
        conversationDataSource.indexRow(id)?.toModel()
            ?: conversationDataSource.findById(id)?.toModel()

    /**
     * 新建会话。
     *
     * @param title 初始标题，为空时用占位标题，首条用户消息写入后自动更新
     * @param parentConversationId 分支来源会话标识，普通会话为 null
     * @return 会话标识
     * @author Joker.X
     */
    suspend fun createConversation(
        title: String? = null,
        parentConversationId: String? = null,
    ): String = writeLock.mutex.withLock {
        createConversationLocked(title, parentConversationId)
    }

    /**
     * 取最近更新的会话；一个都没有时新建一个。
     *
     * @return 会话标识
     * @author Joker.X
     */
    suspend fun ensureConversation(): String = writeLock.mutex.withLock {
        conversationDataSource.latest()?.id ?: createConversationLocked(null)
    }

    /**
     * 重命名会话。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    suspend fun rename(id: String, title: String) = writeLock.mutex.withLock {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return@withLock
        conversationDataSource.updateTitle(id, trimmed.take(AiConversationTitles.MAX_LENGTH))
        conversationDataSource.updateUpdatedAt(id, System.currentTimeMillis())
    }

    /**
     * 设置或取消置顶。
     *
     * @param id 会话标识
     * @param pinned 是否置顶
     * @author Joker.X
     */
    suspend fun setPinned(id: String, pinned: Boolean) = writeLock.mutex.withLock {
        conversationDataSource.updatePinned(id, if (pinned) System.currentTimeMillis() else null)
    }

    /**
     * 更新会话运行状态。
     *
     * @param id 会话标识
     * @param status 状态
     * @author Joker.X
     */
    suspend fun updateStatus(id: String, status: AiChatConversationStatus) = writeLock.mutex.withLock {
        conversationDataSource.updateStatus(id, status.value, System.currentTimeMillis())
    }

    /**
     * 删除会话及其消息与截图。
     *
     * 消息删除与外键级联双保险：先按会话删除消息行，再删除会话行。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    suspend fun delete(id: String) {
        writeLock.mutex.withLock {
            messageDataSource.deleteByConversation(id)
            conversationDataSource.deleteById(id)
        }
        imageStore.deleteConversation(id)
    }

    /**
     * 清空全部会话。
     *
     * @author Joker.X
     */
    suspend fun clearAll() {
        val ids = writeLock.mutex.withLock {
            val all = conversationDataSource.indexRows().map { row -> row.id }
            messageDataSource.deleteAll()
            conversationDataSource.deleteAll()
            all
        }
        ids.forEach { id -> imageStore.deleteConversation(id) }
    }

    /**
     * 新建会话并返回标识，调用方需持有写锁。
     *
     * @param title 初始标题
     * @param parentConversationId 分支来源会话标识
     * @return 会话标识
     * @author Joker.X
     */
    private suspend fun createConversationLocked(
        title: String?,
        parentConversationId: String? = null,
    ): String {
        val now = System.currentTimeMillis()
        val id = imageStore.newId()
        conversationDataSource.upsert(
            AiConversationEntity(
                id = id,
                title = title?.takeIf { it.isNotBlank() } ?: AiConversationTitles.DEFAULT,
                createdAt = now,
                updatedAt = now,
                parentConversationId = parentConversationId?.takeIf { it.isNotBlank() },
                status = AiChatConversationStatus.IDLE.value,
            ),
        )
        return id
    }
}
