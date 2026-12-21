package com.joker.defthand.feature.ai.impl.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.view.showLocalModelImportSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** 本地模型导入会话入口与持久化。 */
@HiltViewModel
class LocalModelImportSheetViewModel @Inject constructor(
    private val modelRepository: LocalModelRepository,
) : BaseViewModel() {
    /**
     * 文件名仅作为初值，留空时由仓库按源文件名回填。
     * @param uri 模型文件地址
     */
    fun onOpenSheet(uri: Uri) {
        val name = modelRepository.displayNameOf(uri)?.substringBeforeLast('.').orEmpty()
        showLocalModelImportSheet(name) { draft ->
            viewModelScope.launch {
                modelRepository.importModel(
                    uri = uri,
                    displayName = draft.name,
                    config = draft.config,
                    supportVision = draft.supportVision,
                    speculativeDecoding = draft.speculativeDecoding,
                    accelerators = draft.accelerators.map { it.name.lowercase() },
                )
            }
        }
    }
}
