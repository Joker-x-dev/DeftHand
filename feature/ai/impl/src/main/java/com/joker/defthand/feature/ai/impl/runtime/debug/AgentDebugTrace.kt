package com.joker.defthand.feature.ai.impl.runtime.debug

import android.content.pm.ApplicationInfo
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * 当前对话的 Agent 运行调试记录。
 *
 * 按会话标识保存请求、响应、工具调用与运行失败等原始数据，供调试页查看当前对话的完整过程；
 * 记录只驻留内存且仅在可调试构建生效，不写入数据库，也不参与上下文组装。
 *
 * @author Joker.X
 */
internal object AgentDebugTrace {

    /** 每个会话保留的最大记录条数。 */
    private const val CAPACITY_PER_CONVERSATION = 200

    /** 单条详情保留的最大字符数。 */
    private const val DETAIL_CHARS = 300_000

    /**
     * 记录类别。
     *
     * @property label 界面展示的分类名称
     * @author Joker.X
     */
    enum class Kind(val label: String) {
        /** 每轮发给模型的请求。 */
        REQUEST("请求"),

        /** 模型返回的原始响应。 */
        RESPONSE("响应"),

        /** 工具调用与执行结果。 */
        TOOL("工具"),

        /** 端侧引擎参数。 */
        ENGINE("引擎"),

        /** 运行失败。 */
        ERROR("错误"),
    }

    /**
     * 单条调试记录。
     *
     * @property sequence 进程内递增序号，用于界面稳定排序
     * @property timestamp 记录时间
     * @property round 所属轮次，未知时为 0
     * @property runId 所属运行标识，空字符串表示未提供运行标识的记录
     * @property kind 记录类别
     * @property title 记录标题
     * @property detail 原始明细
     * @author Joker.X
     */
    data class Record(
        val sequence: Long,
        val timestamp: Long,
        val round: Int,
        val runId: String = "",
        val kind: Kind,
        val title: String,
        val detail: String,
    )

    /**
     * 当前构建是否可调试。
     *
     * 调试入口与记录只在调试构建生效，正式包不收集任何运行数据。
     *
     * @return 可调试时为 true
     * @author Joker.X
     */
    val available: Boolean
        get() {
            val application = AppRuntimeContext.applicationOrNull ?: return false
            return application.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        }

    private val _records = MutableStateFlow<Map<String, List<Record>>>(emptyMap())

    private var sequence = 0L

    /**
     * 追加一条调试记录。
     *
     * 非调试构建或会话标识为空时直接返回，调用方无需判断构建类型。
     *
     * @param conversationId 所属会话标识
     * @param kind 记录类别
     * @param title 记录标题
     * @param detail 原始明细
     * @param round 所属轮次
     * @param runId 所属运行标识，同一次运行的请求、响应、工具与错误记录共用一个标识
     * @author Joker.X
     */
    fun record(
        conversationId: String?,
        kind: Kind,
        title: String,
        detail: String,
        round: Int = 0,
        runId: String = "",
    ) {
        if (!available) return
        val key = conversationId?.takeIf { it.isNotBlank() } ?: return
        val bounded = if (detail.length <= DETAIL_CHARS) {
            detail
        } else {
            detail.take(DETAIL_CHARS) + "\n…（已截断）"
        }
        synchronized(this) {
            val entry = Record(
                sequence = ++sequence,
                timestamp = System.currentTimeMillis(),
                round = round,
                runId = runId,
                kind = kind,
                title = title,
                detail = bounded,
            )
            val current = _records.value[key].orEmpty()
            val next = (current + entry).let { list ->
                if (list.size > CAPACITY_PER_CONVERSATION) list.takeLast(CAPACITY_PER_CONVERSATION) else list
            }
            _records.value = _records.value + (key to next)
        }
    }

    /**
     * 观察指定会话的调试记录。
     *
     * @param conversationId 会话标识
     * @return 按时间正序排列的记录流
     * @author Joker.X
     */
    fun observe(conversationId: String?): Flow<List<Record>> {
        val key = conversationId?.takeIf { it.isNotBlank() } ?: return flowOf(emptyList())
        if (!available) return flowOf(emptyList())
        return _records.map { records -> records[key].orEmpty() }.distinctUntilChanged()
    }

    /**
     * 清空指定会话的调试记录。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    fun clear(conversationId: String?) {
        val key = conversationId?.takeIf { it.isNotBlank() } ?: return
        synchronized(this) {
            _records.value = _records.value - key
        }
    }
}
