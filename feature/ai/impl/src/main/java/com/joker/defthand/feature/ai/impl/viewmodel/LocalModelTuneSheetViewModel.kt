package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.view.showLocalModelTuneSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** 本地模型调参会话入口与持久化。 */
@HiltViewModel
class LocalModelTuneSheetViewModel @Inject constructor(
    private val configStore: LocalModelConfigStoreRepository,
    private val agentDefaultsState: AiAgentDefaultsState,
) : BaseViewModel() {
    /**
     * 按当前模型能力限定可编辑参数，保存绑定打开弹层时的模型。
     * @param model 目标本地模型
     */
    fun onOpenSheet(model: LocalModel) {
        val config = configStore.effective(model, agentDefaultsState.thinkingEnabled.value)
        val options = model.accelerators
            .mapNotNull { label -> ModelBackend.entries.find { it.name.equals(label.trim(), ignoreCase = true) } }
            .ifEmpty { listOf(ModelBackend.GPU, ModelBackend.CPU) }
        showLocalModelTuneSheet(
            initial = config,
            acceleratorOptions = options,
            maxTokensRange = model.maxContextLength.takeIf { it > 0 }?.let { minOf(2000, it)..it },
            showSpeculative = model.speculativeDecoding,
            showThinkingBudget = model.supportThinking,
            showAgent = model.supportAgent,
        ) { snapshot ->
            viewModelScope.launch { configStore.save(model.id, snapshot) }
        }
    }
}
