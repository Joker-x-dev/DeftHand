package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.form.showFormFeedback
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
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskEditorField
import com.joker.defthand.feature.ai.impl.model.scheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.model.validateScheduledTaskDraft
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorMode
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 定时任务编辑器 ViewModel。
 *
 * 新建时可套用内置模板，编辑时回填已有任务；表单会话统一由 [BaseFormViewModel] 持有，
 * 校验按字段收集错误，保存成功后返回上一页。模型下拉项来自已启用的云端配置与可用端侧模型，
 * 空值表示跟随全局默认模型。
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
) : BaseFormViewModel<ScheduledTaskDraft, ScheduledTaskEditorField, String>(
    initial = ScheduledTaskDraft(),
    validator = { draft ->
        validateScheduledTaskDraft(
            draft = draft,
            messages = scheduledTaskDraftMessages(AppRuntimeContext.application),
            texts = ScheduledTaskTexts.default(),
            nowMs = System.currentTimeMillis(),
            zone = ZoneId.systemDefault(),
        )
    },
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ScheduledTaskEditorUiState>(ScheduledTaskEditorUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ScheduledTaskEditorUiState> = _uiState.asStateFlow()

    /** 原任务，新建时为空任务。 */
    private var baseTask: ScheduledTask = ScheduledTask(id = "", name = "", prompt = "", enabled = true)

    /** 当前编辑模式，由导航参数解析，与页面标题共用同一判断。 */
    val mode: ScheduledTaskEditorMode = ScheduledTaskEditorMode.fromTaskId(navKey.taskId)

    /** 是否为编辑已有任务。 */
    val isEditing: Boolean get() = mode.isEditing

    /** 跟随仓库加载、禁用和恢复状态更新可选模型，保留草稿绑定。 */
    val modelOptions: StateFlow<List<ScheduledTaskModelOption>> =
        combine(providerConfigRepository.configs, localModelRepository.models) { configs, models ->
            val application = AppRuntimeContext.application
            val defaultFollow = application.getString(AiImplRes.string.ai_scheduled_ui_model_follow_default)
            val options = mutableListOf(ScheduledTaskModelOption("", defaultFollow))
            configs
                .filter { it.enabled && it.ready }
                .forEach { config ->
                    options += ScheduledTaskModelOption(
                        id = config.configId,
                        label = config.providerName + " / " + config.modelDisplayName.ifBlank { config.model },
                    )
                }
            models
                .filter { it.supportAgent }
                .forEach { model ->
                    options += ScheduledTaskModelOption(
                        id = model.id,
                        label = application.getString(
                            AiImplRes.string.ai_scheduled_ui_model_local_prefix,
                            model.displayName.ifBlank { model.id },
                        ),
                    )
                }
            options.toList()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 思考强度下拉值列表，首项表示跟随全局。 */
    val reasoningOptions: List<String> =
        listOf(REASONING_FOLLOW) + ReasoningEffort.entries.map { it.wireValue }

    init {
        viewModelScope.launch {
            val application = AppRuntimeContext.application
            if (mode.isEditing) {
                val task = repository.getTask(navKey.taskId)
                if (task == null) {
                    _uiState.value = ScheduledTaskEditorUiState.NotFound
                    return@launch
                }
                baseTask = task
                form.load(ScheduledTaskDraftMapper.fromTask(task))
                _uiState.value = ScheduledTaskEditorUiState.Ready
            } else {
                val preset = ScheduledTaskPresets.find(navKey.presetId)
                form.load(
                    if (preset != null) {
                        ScheduledTaskDraftMapper.fromPreset(preset, application)
                    } else {
                        ScheduledTaskDraft()
                    },
                )
                _uiState.value = ScheduledTaskEditorUiState.Ready
            }
        }
    }

    /**
     * 替换完整草稿；提交期间由表单会话拒绝写入。
     * @param next 新的不可变草稿
     */
    fun updateDraft(next: ScheduledTaskDraft) {
        form.update(next)
    }

    /**
     * 切换某个重复星期的选中状态。
     * @param day 星期序号，1 表示周一
     */
    fun toggleDay(day: Int) {
        val current = draft.value
        val days = if (day in current.daysOfWeek) current.daysOfWeek - day else current.daysOfWeek + day
        updateDraft(current.copy(daysOfWeek = days))
    }

    /**
     * 持久化校验通过的草稿。
     * @param snapshot 当前表单快照
     * @return 实际保存后回填的草稿
     */
    override suspend fun persist(snapshot: ScheduledTaskDraft): ScheduledTaskDraft {
        val application = AppRuntimeContext.application
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val messages: ScheduledTaskDraftMessages = scheduledTaskDraftMessages(application)
        val result = ScheduledTaskDraftMapper.toTask(
            draft = snapshot,
            base = baseTask,
            nowMs = now,
            zone = zone,
            texts = ScheduledTaskTexts.default(),
            messages = messages,
        )
        val task = when (result) {
            is ScheduledTaskDraftResult.Valid -> result.task
            is ScheduledTaskDraftResult.Invalid -> error(result.message)
        }
        val enabled = if (isEditing) baseTask.enabled else true
        val saved = repository.saveTask(task.copy(enabled = enabled), now, zone)
        return ScheduledTaskDraftMapper.fromTask(saved)
    }

    /**
     * 展示保存结果，成功后返回上一页。
     * @param result 本次提交结果
     */
    override fun onResult(result: Result<ScheduledTaskDraft>) {
        showFormFeedback(
            result = result,
            success = AiImplRes.string.ai_scheduled_ui_saved,
            failure = AiImplRes.string.ai_scheduled_ui_save_failed,
        )
        if (result.isSuccess) navigateBack()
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
