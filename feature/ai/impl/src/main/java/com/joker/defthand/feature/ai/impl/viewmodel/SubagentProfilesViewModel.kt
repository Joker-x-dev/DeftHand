package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.feature.ai.impl.model.SubagentProfileDraft
import com.joker.defthand.feature.ai.impl.model.SubagentProfileError
import com.joker.defthand.feature.ai.impl.model.SubagentProfilesNotice
import com.joker.defthand.feature.ai.impl.model.validateSubagentProfileDraft
import com.joker.defthand.feature.ai.impl.state.SubagentProfilesUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 子代理档案页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；档案列表、编辑草稿、表单错误、保存中标记、待确认删除项与操作提示
 * 都是独立业务状态。ViewModel 负责校验输入、读写档案仓库并挑选可选工具：
 * 工具候选来自工具目录布局，子代理工具与独占前台交互的工具不会出现在候选中。
 *
 * @param repository 档案仓库
 * @param aiToolCatalogState 工具目录状态，提供可选工具名
 * @author Joker.X
 */
@HiltViewModel
internal class SubagentProfilesViewModel @Inject constructor(
    private val repository: SubagentProfileRepository,
    aiToolCatalogState: AiToolCatalogState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<SubagentProfilesUiState>(SubagentProfilesUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<SubagentProfilesUiState> = _uiState.asStateFlow()

    /** 对外暴露的档案列表，内置档案在前。 */
    val profiles: StateFlow<List<SubagentProfile>> = repository.profiles

    /** 编辑草稿可变状态源，null 表示弹层关闭。 */
    private val _editor = MutableStateFlow<SubagentProfileDraft?>(null)

    /** 对外暴露的编辑草稿。 */
    val editor: StateFlow<SubagentProfileDraft?> = _editor.asStateFlow()

    /** 表单校验错误可变状态源。 */
    private val _editorError = MutableStateFlow<SubagentProfileError?>(null)

    /** 对外暴露的表单校验错误。 */
    val editorError: StateFlow<SubagentProfileError?> = _editorError.asStateFlow()

    /** 保存中标记可变状态源。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存中标记。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 待确认删除的档案可变状态源。 */
    private val _pendingDelete = MutableStateFlow<SubagentProfile?>(null)

    /** 对外暴露的待确认删除档案。 */
    val pendingDelete: StateFlow<SubagentProfile?> = _pendingDelete.asStateFlow()

    /** 操作提示可变状态源。 */
    private val _notice = MutableStateFlow<SubagentProfilesNotice?>(null)

    /** 对外暴露的操作提示。 */
    val notice: StateFlow<SubagentProfilesNotice?> = _notice.asStateFlow()

    /** 对外暴露的可选工具名，按名称排序。 */
    val availableTools: StateFlow<List<String>> = aiToolCatalogState.groups
        .map { groups ->
            groups
                .flatMap { group -> group.tools }
                .map { tool -> tool.name }
                // 子代理工具本身与独占前台交互的工具不能授给子代理。
                .filterNot { name -> name in SubagentToolNames.ALL || name in SubagentToolNames.GUI_FORBIDDEN }
                .distinct()
                .sorted()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    init {
        load()
    }

    /** 重新读取持久化档案，用于读取失败后的重试。 */
    fun onRetry() = load()

    /** 打开新增弹层。 */
    fun onAddClick() {
        _editorError.value = null
        _editor.value = SubagentProfileDraft()
    }

    /**
     * 打开档案弹层。
     *
     * 内置档案以只读形态打开，只允许在列表上切换启停；自定义档案按编辑形态打开。
     *
     * @param profile 档案
     * @author Joker.X
     */
    fun onProfileClick(profile: SubagentProfile) {
        _editorError.value = null
        _editor.value = SubagentProfileDraft.from(profile)
    }

    /** 关闭档案弹层。 */
    fun onEditorDismiss() {
        _editor.value = null
        _editorError.value = null
    }

    /**
     * 切换档案启用状态。
     *
     * @param profile 档案
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onEnabledChange(profile: SubagentProfile, enabled: Boolean) {
        viewModelScope.launch {
            repository.setProfileEnabled(profile.name, enabled)
                .onFailure { _notice.value = SubagentProfilesNotice.TOGGLE_FAILED }
        }
    }

    /**
     * 更新档案名输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onNameChange(value: String) = updateDraft { draft -> draft.copy(name = value) }

    /**
     * 更新摘要输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onSummaryChange(value: String) = updateDraft { draft -> draft.copy(summary = value) }

    /**
     * 更新适用场景输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onWhenToUseChange(value: String) = updateDraft { draft -> draft.copy(whenToUse = value) }

    /**
     * 更新角色指令输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onRoleChange(value: String) = updateDraft { draft -> draft.copy(roleInstruction = value) }

    /**
     * 更新显式工具集输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onExplicitToolsChange(value: String) = updateDraft { draft -> draft.copy(explicitTools = value) }

    /**
     * 更新禁用工具集输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onDisabledToolsChange(value: String) = updateDraft { draft -> draft.copy(disabledTools = value) }

    /**
     * 更新写入与命令权限。
     *
     * @param allowed 是否允许
     * @author Joker.X
     */
    fun onAllowWriteChange(allowed: Boolean) =
        updateDraft { draft -> draft.copy(allowFileWriteAndTerminal = allowed) }

    /** 校验并保存编辑草稿。 */
    fun onSave() {
        val draft = _editor.value ?: return
        if (draft.readOnly) return
        val error = validateSubagentProfileDraft(draft)
        if (error != null) {
            _editorError.value = error
            return
        }
        viewModelScope.launch {
            _saving.value = true
            val profile = draft.toProfile()
            val result = if (draft.existing) {
                repository.updateProfile(profile)
            } else {
                repository.addProfile(profile).map { }
            }
            _saving.value = false
            result.onSuccess {
                _editor.value = null
                _editorError.value = null
                _notice.value = SubagentProfilesNotice.SAVED
            }.onFailure {
                _notice.value = SubagentProfilesNotice.SAVE_FAILED
            }
        }
    }

    /** 从编辑弹层请求删除当前档案。 */
    fun onDeleteFromEditor() {
        val draft = _editor.value ?: return
        if (draft.builtin) return
        val profile = repository.profiles.value.firstOrNull { item -> item.name == draft.name } ?: return
        _editor.value = null
        _pendingDelete.value = profile
    }

    /** 取消删除。 */
    fun onDeleteCancel() {
        _pendingDelete.value = null
    }

    /** 确认删除。 */
    fun onDeleteConfirm() {
        val profile = _pendingDelete.value ?: return
        _pendingDelete.value = null
        viewModelScope.launch {
            repository.deleteProfile(profile.name)
                .onSuccess { _notice.value = SubagentProfilesNotice.DELETED }
                .onFailure { _notice.value = SubagentProfilesNotice.DELETE_FAILED }
        }
    }

    /** 消费操作提示。 */
    fun onNoticeConsumed() {
        _notice.value = null
    }

    /**
     * 更新编辑草稿并清除校验错误。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private fun updateDraft(transform: (SubagentProfileDraft) -> SubagentProfileDraft) {
        val draft = _editor.value ?: return
        if (draft.readOnly) return
        _editor.value = transform(draft)
        _editorError.value = null
    }

    /** 读取持久化档案并进入对应页面阶段。 */
    private fun load() {
        viewModelScope.launch {
            _uiState.value = SubagentProfilesUiState.Loading
            _uiState.value = if (repository.reload().isSuccess) {
                SubagentProfilesUiState.Success
            } else {
                SubagentProfilesUiState.Error
            }
        }
    }

    private companion object {

        /** 页面不可见后保留状态的等待时长。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
