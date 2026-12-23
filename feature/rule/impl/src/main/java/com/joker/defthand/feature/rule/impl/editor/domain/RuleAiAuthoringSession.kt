package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.rule.RuleSelectorAuthoring
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringMessage
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringRole
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringSuggestion
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 编辑页共用的「AI 写规则」对话会话。
 *
 * 交互按对话组织（和首页 AI 一致的心智）：用户说一句 → 取最近快照 → 定位目标节点 →
 * 模型提议 → **本地引擎在同一份快照上验证** → 以"回复 + 候选卡片"的形式呈现；
 * 用户可点卡片应用，也可继续追问。四个编辑页共用本会话，只各自决定"应用后写到哪里"。
 *
 * @param engineProvider 用户在 AI 页选择的推理引擎
 * @param snapshotRepository 快照仓库
 * @author Joker.X
 */
class RuleAiAuthoringSession internal constructor(
    private val engineProvider: AiEngineProvider,
    private val snapshotRepository: RuleEditorSnapshotSource,
) {

    /**
     * 基于快照仓库创建会话。
     *
     * @param engineProvider 推理引擎提供者
     * @param snapshotRepository 快照仓库
     */
    constructor(
        engineProvider: AiEngineProvider,
        snapshotRepository: RuleSnapshotRepository,
    ) : this(
        engineProvider = engineProvider,
        snapshotRepository = object : RuleEditorSnapshotSource {
            override suspend fun capture(): Boolean = snapshotRepository.capture()

            override suspend fun latestSnapshot(): NodeSnapshot? = snapshotRepository.latestSnapshot()
        },
    )

    /** 对外暴露的对话状态 */
    private val _state = MutableStateFlow(RuleEditorAuthoringUiState())

    /** AI 写规则对话状态：消息列表、候选与生成中标记 */
    val state: StateFlow<RuleEditorAuthoringUiState> = _state.asStateFlow()

    /** 消息自增标识 */
    private val nextId = AtomicLong(0)

    /**
     * 更新输入框内容。
     *
     * @param text 输入内容
     * @author Joker.X
     */
    fun onInputChange(text: String) {
        _state.value = _state.value.copy(input = text)
    }

    /**
     * 采集当前页面快照，供选择器验证使用。
     *
     * @return 是否采集成功
     * @author Joker.X
     */
    suspend fun capture(announce: Boolean = true): Boolean {
        val captured = snapshotRepository.capture()
        if (announce) {
            appendAssistant(
                text = AppDialogState.resolveString(
                    if (captured) RuleRes.string.rule_editor_ai_captured else RuleRes.string.rule_editor_snapshot_capture_failed,
                ),
            )
        }
        return captured
    }

    /**
     * 发送一句需求，AI 回复候选选择器。
     *
     * 文本留空表示"我不指定目标，你来挑"：自动选最像可点控件的节点。
     *
     * @param text 用户输入
     * @param existingSelectors 规则里已有的选择器，避免重复
     * @author Joker.X
     */
    suspend fun send(text: String, existingSelectors: List<String> = emptyList()) {
        val keyword = text.trim()
        _state.value = _state.value.copy(
            running = true,
            input = "",
            messages = _state.value.messages + RuleEditorAuthoringMessage(
                id = nextId.incrementAndGet(),
                role = RuleEditorAuthoringRole.User,
                text = keyword.ifBlank { AppDialogState.resolveString(RuleRes.string.rule_editor_ai_auto_target) },
            ),
        )
        // 没有快照就地采一张：否则链路在这里断掉，用户还得自己去找采集入口
        var root = snapshotRepository.latestSnapshot()
        if (root == null && capture(announce = false)) {
            root = snapshotRepository.latestSnapshot()
        }
        if (root == null) {
            finish(AppDialogState.resolveString(RuleRes.string.rule_editor_ai_no_snapshot))
            return
        }
        val outcome = if (keyword.isBlank()) {
            RuleSelectorAuthoring.resolveAutoTarget(root)?.let { target ->
                RuleSelectorAuthoring.suggest(engineProvider, root, target, AUTOMATIC_INTENT)
            }
        } else {
            RuleSelectorAuthoring.suggestByKeyword(
                engineProvider = engineProvider,
                root = root,
                keyword = keyword,
                existingSelectors = existingSelectors,
            )
        }
        when {
            outcome == null -> finish(
                if (keyword.isBlank()) {
                    AppDialogState.resolveString(RuleRes.string.rule_editor_ai_no_target_auto)
                } else {
                    AppDialogState.resolveString(RuleRes.string.rule_editor_ai_no_target, keyword)
                },
            )

            outcome.suggestions.isEmpty() -> finish(
                AppDialogState.resolveString(
                    RuleRes.string.rule_editor_ai_no_suggestion,
                    outcome.rejected.firstOrNull().orEmpty(),
                ),
            )

            else -> finish(
                text = AppDialogState.resolveString(
                    RuleRes.string.rule_editor_ai_reply_candidates,
                    outcome.suggestions.size,
                ),
                candidates = outcome.suggestions.map { suggestion ->
                    RuleEditorAuthoringSuggestion(
                        selector = suggestion.selector,
                        matchCount = suggestion.matchCount,
                    )
                },
            )
        }
    }

    /**
     * 兼容入口：按关键词生成（等价于 [send]）。
     *
     * @param keyword 关键词
     * @param existingSelectors 已有选择器
     * @author Joker.X
     */
    suspend fun authorByKeyword(keyword: String, existingSelectors: List<String> = emptyList()) {
        send(text = keyword, existingSelectors = existingSelectors)
    }

    /**
     * 清理对话（用户关闭弹层或已应用候选）。
     *
     * @author Joker.X
     */
    fun reset() {
        _state.value = RuleEditorAuthoringUiState()
    }

    /**
     * 追加一条 AI 回复并结束本轮。
     *
     * @param text 回复文本
     * @param candidates 附带的候选选择器
     * @author Joker.X
     */
    private fun finish(text: String, candidates: List<RuleEditorAuthoringSuggestion> = emptyList()) {
        _state.value = _state.value.copy(running = false)
        appendAssistant(text = text, candidates = candidates)
    }

    /**
     * 追加一条 AI 消息。
     *
     * @param text 消息文本
     * @param candidates 附带的候选选择器
     * @author Joker.X
     */
    private fun appendAssistant(
        text: String,
        candidates: List<RuleEditorAuthoringSuggestion> = emptyList(),
    ) {
        _state.value = _state.value.copy(
            messages = _state.value.messages + RuleEditorAuthoringMessage(
                id = nextId.incrementAndGet(),
                role = RuleEditorAuthoringRole.Assistant,
                text = text,
                candidates = candidates,
            ),
        )
    }

    /**
     * 留空交给 AI 挑目标时给模型的意图描述。
     */
    private companion object {
        /** 用于提示模型"挑最像可点控件的那个" */
        const val AUTOMATIC_INTENT = "页面上最像可点击控件的那个元素"
    }
}
