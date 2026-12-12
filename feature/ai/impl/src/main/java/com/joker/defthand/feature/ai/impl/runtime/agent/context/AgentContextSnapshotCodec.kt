package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentContextSnapshot
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * 上下文快照编解码。
 *
 * 快照以 kotlinx.serialization 编码为 JSON，编解码共用同一份配置：忽略未知字段以兼容新增字段，
 * 省略默认值以压缩体积。编码与解码都校验 [AgentContextSnapshot.version] 与运行操作标识，
 * 版本不兼容的历史数据直接拒绝，避免按旧结构恢复出错误的会话上下文。
 *
 * @author Joker.X
 */
@Singleton
internal class AgentContextSnapshotCodec @Inject constructor() {

    /** 快照 JSON 编解码配置。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    /**
     * 编码上下文快照。
     *
     * @param snapshot 上下文快照
     * @return JSON 文本
     * @throws IllegalArgumentException 版本不受支持或缺少运行操作标识时
     * @author Joker.X
     */
    fun encode(snapshot: AgentContextSnapshot): String {
        validate(snapshot)
        return json.encodeToString(snapshot)
    }

    /**
     * 解码上下文快照。
     *
     * @param raw JSON 文本，为空表示没有可用快照
     * @return 上下文快照，文本为空时为 null
     * @throws IllegalArgumentException 版本不受支持、缺少运行操作标识或 JSON 结构不兼容时
     * @author Joker.X
     */
    fun decode(raw: String?): AgentContextSnapshot? {
        if (raw.isNullOrBlank()) return null
        val snapshot = json.decodeFromString<AgentContextSnapshot>(raw)
        validate(snapshot)
        return snapshot
    }

    /**
     * 校验快照结构。
     *
     * @param snapshot 上下文快照
     * @throws IllegalArgumentException 版本不受支持或缺少运行操作标识时
     * @author Joker.X
     */
    fun validate(snapshot: AgentContextSnapshot) {
        require(snapshot.version == AgentContextSnapshot.CONTEXT_SNAPSHOT_VERSION) {
            "上下文快照版本不受支持：${snapshot.version}"
        }
        require(snapshot.operationId.isNotBlank()) {
            "上下文快照缺少运行操作标识"
        }
    }
}
