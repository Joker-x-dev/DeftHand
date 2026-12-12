package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import kotlinx.coroutines.flow.Flow

/**
 * AI 会话本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiConversationDataSource {

    /**
     * 观察会话列表，置顶优先、其余按更新时间倒序。
     *
     * @return 会话列表投影流
     * @author Joker.X
     */
    fun observeIndex(): Flow<List<AiConversationIndexRow>>

    /**
     * 读取会话列表快照。
     *
     * @return 会话列表投影
     * @author Joker.X
     */
    suspend fun indexRows(): List<AiConversationIndexRow>

    /**
     * 读取单个会话的列表投影。
     *
     * @param id 会话标识
     * @return 会话投影，不存在时为 null
     * @author Joker.X
     */
    suspend fun indexRow(id: String): AiConversationIndexRow?

    /**
     * 读取单个会话。
     *
     * @param id 会话标识
     * @return 会话，不存在时为 null
     * @author Joker.X
     */
    suspend fun findById(id: String): AiConversationEntity?

    /**
     * 读取最近更新的会话。
     *
     * @return 会话，无会话时为 null
     * @author Joker.X
     */
    suspend fun latest(): AiConversationEntity?

    /**
     * 写入或覆盖会话。
     *
     * @param entity 会话实体
     * @author Joker.X
     */
    suspend fun upsert(entity: AiConversationEntity)

    /**
     * 更新标题。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    suspend fun updateTitle(id: String, title: String)

    /**
     * 刷新最后更新时间。
     *
     * @param id 会话标识
     * @param updatedAt 更新时间戳
     * @author Joker.X
     */
    suspend fun updateUpdatedAt(id: String, updatedAt: Long)

    /**
     * 更新运行状态。
     *
     * @param id 会话标识
     * @param status 状态数值
     * @param updatedAt 更新时间戳
     * @author Joker.X
     */
    suspend fun updateStatus(id: String, status: Int, updatedAt: Long)

    /**
     * 设置或取消置顶。
     *
     * @param id 会话标识
     * @param pinnedAt 置顶时间戳，取消置顶传 null
     * @author Joker.X
     */
    suspend fun updatePinned(id: String, pinnedAt: Long?)

    /**
     * 删除会话，消息由外键级联删除。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    suspend fun deleteById(id: String)

    /** 清空全部会话。 */
    suspend fun deleteAll()

    /**
     * 统计会话数量。
     *
     * @return 会话总数
     * @author Joker.X
     */
    suspend fun count(): Int
}
