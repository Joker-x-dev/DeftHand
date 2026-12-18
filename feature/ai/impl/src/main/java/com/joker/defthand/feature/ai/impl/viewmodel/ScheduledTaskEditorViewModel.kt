package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskPresets
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraft
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftMapper
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftResult
import com.joker.defthand.feature.ai.impl.model.scheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorMode
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 定时任务编辑器 ViewModel。
 *
 * 新建时可套用内置模板，编辑时回填已有任务；草稿变化即时更新，保存前统一校验并落库。
 * 模型下拉项来自已启用的云端配置与可用端侧模型，空值表示跟随全局默认模型。
 *
 * @param navKey 导航参数，携带待编辑任务或预设模板标识
 * @param repository 定时任务仓库，负责读取原任务与保存
 * @param providerConfigRepository 云端供应商配置仓库，用于列出可选的云端模型
 * @param localModelRepository 端侧模型仓库，用于列出支持 Agent 的本地模型
 */
@HiltViewModel(assistedFactory = ScheduledTaskEditorViewModel.Factory::class)
internal class ScheduledTaskEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ScheduledTaskEditor,
    private val repository: ScheduledTaskRepository,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ScheduledTaskEditorUiState>(ScheduledTaskEditorUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ScheduledTaskEditorUiState> = _uiState.asStateFlow()

    /** 编辑草稿可变状态源。 */
    private val _draft = MutableStateFlow(ScheduledTaskDraft())

    /** 对外暴露的编辑草稿。 */
    val draft: StateFlow<ScheduledTaskDraft> = _draft.asStateFlow()

    /** 是否正在保存。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存中状态。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 提示文案可变状态源。 */
    private val _notice = MutableStateFlow<String?>(null)

    /** 对外暴露的校验或保存提示，null 表示无提示。 */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** 原任务，新建时为空任务。 */
    private var baseTask: ScheduledTask = ScheduledTask(id = "", name = "", prompt = "", enabled = true)

    /** 当前编辑模式，由导航参数解析，与页面标题共用同一判断。 */
    val mode: ScheduledTaskEditorMode = ScheduledTaskEditorMode.fromTaskId(navKey.taskId)

    /** 是否为编辑已有任务。 */
    val isEditing: Boolean get() = mode.isEditing

    /** 模型下拉项，首项为跟随全局默认。 */
    private val _modelOptions = MutableStateFlow<List<ScheduledTaskModelOption>>(emptyList())

    /** 对外暴露的模型下拉项。 */
    val modelOptions: StateFlow<List<ScheduledTaskModelOption>> = _modelOptions.asStateFlow()

    /** 思考强度下拉值列表，首项表示跟随全局。 */
    val reasoningOptions: List<String> =
        listOf(REASONING_FOLLOW) + ReasoningEffort.entries.map { it.wireValue }

    init {
        viewModelScope.launch {
            val application = AppRuntimeContext.application
            val defaultFollow = application.getString(AiImplRes.string.ai_scheduled_ui_model_follow_default)
            val options = mutableListOf(ScheduledTaskModelOption("", defaultFollow))
            providerConfigRepository.configs.value
                .filter { it.enabled && it.ready }
                .forEach { config ->
                    options += ScheduledTaskModelOption(
                        id = config.configId,
                        label = config.providerName + " / " + config.modelDisplayName.ifBlank { config.model },
                    )
                }
            localModelRepository.models.value
                .filter { it.supportAgent }
                .forEach { model ->
                    options += ScheduledTaskModelOption(id = model.id, label = application.getString(
                            AiImplRes.string.ai_scheduled_ui_model_local_prefix,
                            model.displayName.ifBlank { model.id },
                        ))
                }
            _modelOptions.value = options
            if (mode.isEditing) {
                val task = repository.getTask(navKey.taskId)
                if (task == null) {
                    _uiState.value = ScheduledTaskEditorUiState.NotFound
                    return@launch
                }
                baseTask = task
                _draft.value = ScheduledTaskDraftMapper.fromTask(task)
                _uiState.value = ScheduledTaskEditorUiState.Ready
            } else {
                val preset = ScheduledTaskPresets.find(navKey.presetId)
                _draft.value = if (preset != null) {
                    ScheduledTaskDraftMapper.fromPreset(preset, application)
                } else {
                    ScheduledTaskDraft()
                }
                _uiState.value = ScheduledTaskEditorUiState.Ready
            }
        }
    }

    /** 替换完整草稿并清除旧提示。 */
    fun updateDraft(next: ScheduledTaskDraft) {
        _draft.value = next
        _notice.value = null
    }

    /** 切换某个重复星期的选中状态。 */
    fun toggleDay(day: Int) {
        val current = _draft.value
        val days = if (day in current.daysOfWeek) current.daysOfWeek - day else current.daysOfWeek + day
        updateDraft(current.copy(daysOfWeek = days))
    }

    /** 校验并保存草稿，成功后返回上一页。 */
    fun save() {
        if (_saving.value) return
        val application = AppRuntimeContext.application
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val messages: ScheduledTaskDraftMessages = scheduledTaskDraftMessages(application)
        val result = ScheduledTaskDraftMapper.toTask(
            draft = _draft.value,
            base = baseTask,
            nowMs = now,
            zone = zone,
            texts = ScheduledTaskTexts.default(),
            messages = messages,
        )
        when (result) {
            is ScheduledTaskDraftResult.Invalid -> _notice.value = result.message
            is ScheduledTaskDraftResult.Valid -> {
                _saving.value = true
                viewModelScope.launch {
                    val enabled = if (isEditing) baseTask.enabled else true
                    val saved = runCatching {
                        repository.saveTask(result.task.copy(enabled = enabled), now, zone)
                    }.getOrNull()
                    _saving.value = false
                    if (saved == null) {
                        _notice.value = application.getString(AiImplRes.string.ai_scheduled_ui_save_failed)
                    } else {
                        AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_saved)
                        navigateBack()
                    }
                }
            }
        }
    }

    companion object {
        /** 思考强度跟随全局的占位值。 */
        private const val REASONING_FOLLOW = ""

        /**
         * 编辑器 ViewModel 的稳定键。
         *
         * 键由导航参数派生，使空白新建、模板新建与各任务编辑在同一个 ViewModelStoreOwner 内
         * 也各自拥有独立实例，避免不同任务标识之间复用旧 ViewModel。
         *
         * @param navKey 编辑页导航参数
         * @return 包含任务标识与模板标识的 ViewModel 键
         */
        fun viewModelKey(navKey: AiRoutes.ScheduledTaskEditor): String =
            "ScheduledTaskEditor:" + navKey.taskId + ":" + navKey.presetId
    }

    /** 编辑器 ViewModel 工厂。 */
    @AssistedFactory
    interface Factory {
        /** 按导航参数创建编辑器 ViewModel。 */
        fun create(navKey: AiRoutes.ScheduledTaskEditor): ScheduledTaskEditorViewModel
    }

}
