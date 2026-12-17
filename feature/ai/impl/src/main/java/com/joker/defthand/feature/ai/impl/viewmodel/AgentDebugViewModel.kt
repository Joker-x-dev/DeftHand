package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugDetails
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugFormatter
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugRound
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/**
 * 当前对话调试页 ViewModel。
 *
 * 跟随进程级当前会话标识，读取该会话的全部消息行与运行期调试记录；
 * 切换会话后页面内容随标识同步更新。
 *
 * @param messageRepository 会话消息仓库
 * @author Joker.X
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class AgentDebugViewModel @Inject constructor(
    private val messageRepository: AiConversationMessageRepository,
) : BaseViewModel() {

    /** 当前会话标识，为空表示尚无会话。 */
    val conversationId: StateFlow<String?> = AiConversationState.currentConversationId

    /** 当前会话信息，未加载到时为 null。 */
    val conversation: StateFlow<AiConversation?> = combine(
        AiConversationState.currentConversationId,
        AiConversationState.conversations,
    ) { id, conversations -> conversations.firstOrNull { conversation -> conversation.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 当前会话的全部消息行，按会话内顺序号升序。 */
    val messages: StateFlow<List<AiMessageEntity>> = AiConversationState.currentConversationId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                messageRepository.observeMessages(id)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 当前会话的运行期原始记录，按时间正序。 */
    val traces: StateFlow<List<AgentDebugTrace.Record>> = AiConversationState.currentConversationId
        .flatMapLatest { id -> AgentDebugTrace.observe(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 按轮次归并后的调试视图，供页面直接渲染。 */
    val rounds: StateFlow<List<AgentDebugRound>> = traces
        .map { records -> AgentDebugDetails.rounds(records) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 消息字段格式化结果，按消息标识索引。 */
    val messageFields: StateFlow<Map<String, List<Pair<String, String>>>> = messages
        .map { rows ->
            rows.associate { message -> message.id to AgentDebugFormatter.messageFields(message) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** 清空当前会话的运行期原始记录，不删除数据库中的消息。 */
    fun onClearTraces() {
        AgentDebugTrace.clear(AiConversationState.currentConversationId.value)
    }
}
