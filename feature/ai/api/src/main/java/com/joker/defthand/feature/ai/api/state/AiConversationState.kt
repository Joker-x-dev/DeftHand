package com.joker.defthand.feature.ai.api.state

import com.joker.defthand.core.foundation.scope.appScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.model.AiConversation

/**
 * AI 会话进程级状态。
 *
 * 会话列表与当前会话标识是所有入口共享的数据：AI 模式页面、首页侧边抽屉都读同一份状态，
 * 侧边抽屉因此不需要依赖 AI 页面的 ViewModel。
 *
 * 持久化统一经 [AiConversationRepository] 与 [AiConversationMessageRepository]，本对象只维护
 * 内存中的只读状态流，写操作转发给仓库；仓库由应用入口在启动时通过 [bind] 注入。
 *
 * @author Joker.X
 */
object AiConversationState {

    /** 会话元信息仓库，应用启动时由 [bind] 注入。 */
    private lateinit var repository: AiConversationRepository

    /** 会话消息仓库，应用启动时由 [bind] 注入。 */
    private lateinit var messageRepository: AiConversationMessageRepository

    private val _conversations = MutableStateFlow<List<AiConversation>>(emptyList())

    /** 全部会话，按置顶与更新时间排序。 */
    val conversations: StateFlow<List<AiConversation>> = _conversations

    private val _currentConversationId = MutableStateFlow<String?>(null)

    /** 每次切换都会替换标记，返回原对话也不能复用旧授权。 */
    @Volatile
    private var selectionToken = Any()

    /**
     * 绑定发起操作时的会话，供异步审批结束时复检。
     * @param id 操作所属会话
     * @return 仅在会话未发生过切换时有效的检查函数
     */
    @Synchronized
    fun bindSelection(id: String?): () -> Boolean {
        val token = selectionToken
        val selected = _currentConversationId.value
        val matches = selected == null || id.isNullOrBlank() || selected == id
        return { matches && token === selectionToken }
    }

    /** 当前会话标识，为空表示尚无会话。 */
    val currentConversationId: StateFlow<String?> = _currentConversationId

    /**
     * 绑定会话仓库并开始观察会话列表。
     *
     * 应用启动时调用一次；已有会话时恢复最近一个，没有任何会话时新建一个，
     * 保证侧边抽屉与对话页都有落点。
     *
     * @param repository 会话元信息仓库
     * @param messageRepository 会话消息仓库
     * @author Joker.X
     */
    fun bind(repository: AiConversationRepository, messageRepository: AiConversationMessageRepository) {
        this.repository = repository
        this.messageRepository = messageRepository
        appScope.launch {
            repository.observeConversations().collect { _conversations.value = it }
        }
        appScope.launch {
            val ensured = repository.ensureConversation()
            // 启动恢复期间已指向指定会话时保留该选择，避免恢复值覆盖外部跳转目标
            synchronized(this@AiConversationState) {
                if (_currentConversationId.value == null) selectConversation(ensured)
            }
        }
    }

    /**
     * 新建会话并切换过去。
     *
     * @author Joker.X
     */
    fun newConversation() {
        appScope.launch {
            selectConversation(repository.createConversation())
        }
    }

    /**
     * 按需新建会话。
     *
     * 当前会话还没有任何消息时再新建会留下多个空会话，主流做法是直接回到现有空会话：
     * 此时不创建，改由调用方收起抽屉并聚焦输入框。
     *
     * @param onBlocked 当前会话为空、无需新建时的回调
     * @author Joker.X
     */
    fun newConversationIfNeeded(onBlocked: () -> Unit) {
        val repo = repository ?: return
        val current = _currentConversationId.value
        appScope.launch {
            val empty = current.isNullOrBlank() ||
                runCatching { messageRepository.messageCount(current) == 0 }.getOrDefault(true)
            if (empty) {
                onBlocked()
            } else {
                selectConversation(repo.createConversation())
            }
        }
    }

    /**
     * 切换当前会话。
     *
     * 会话列表来自数据库，切换只改变内存中的当前标识，不产生写操作。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    @Synchronized
    fun selectConversation(id: String) {
        if (_currentConversationId.value == id) return
        selectionToken = Any()
        _currentConversationId.value = id
    }

    /**
     * 重命名会话。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    fun renameConversation(id: String, title: String) {
        appScope.launch { repository.rename(id, title) }
    }

    /**
     * 设置或取消会话置顶。
     *
     * @param id 会话标识
     * @param pinned 是否置顶
     * @author Joker.X
     */
    fun setPinned(id: String, pinned: Boolean) {
        appScope.launch { repository.setPinned(id, pinned) }
    }

    /**
     * 删除会话及其消息与截图。
     *
     * 删除的是当前会话时自动切换到剩余最新会话。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    fun deleteConversation(id: String) {
        appScope.launch {
            repository.delete(id)
            if (_currentConversationId.value == id) {
                selectConversation(repository.ensureConversation())
            }
        }
    }
}
