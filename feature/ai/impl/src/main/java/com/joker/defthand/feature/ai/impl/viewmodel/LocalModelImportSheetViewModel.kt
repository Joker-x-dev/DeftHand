package com.joker.defthand.feature.ai.impl.viewmodel

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.feature.ai.impl.view.LocalModelImportSheetRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 本地模型导入弹层 ViewModel。
 *
 * 选定文件后配置该模型的默认推理参数（上下文长度、Top-K、Top-P、温度、支持图片、投机解码、
 * 兼容加速器），确认后写入 `ai_local_model` 表。
 *
 * @param modelRepository 端侧本地模型仓库
 * @author Joker.X
 */
@HiltViewModel
class LocalModelImportSheetViewModel @Inject constructor(
    private val modelRepository: LocalModelRepository,
) : BaseViewModel() {

    /** 待导入文件 URI。 */
    private var uri: Uri? = null

    /** 展示名称。 */
    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    /** 默认推理参数（上下文长度、Top-K、Top-P、温度）。 */
    private val _config = MutableStateFlow(LocalModelConfig())
    val config: StateFlow<LocalModelConfig> = _config.asStateFlow()

    /** 是否支持图片输入。 */
    private val _supportVision = MutableStateFlow(false)
    val supportVision: StateFlow<Boolean> = _supportVision.asStateFlow()

    /** 是否支持投机解码。 */
    private val _speculativeDecoding = MutableStateFlow(false)
    val speculativeDecoding: StateFlow<Boolean> = _speculativeDecoding.asStateFlow()

    /** 兼容加速器集合。 */
    private val _accelerators = MutableStateFlow(setOf(ModelBackend.GPU))
    val accelerators: StateFlow<Set<ModelBackend>> = _accelerators.asStateFlow()

    /**
     * 打开导入弹层并重置表单为默认值。
     *
     * @param uri 所选文件 URI
     * @author Joker.X
     */
    fun onOpenSheet(uri: Uri) {
        this.uri = uri
        // 名称默认取文件名（去掉扩展名）。
        _name.value = modelRepository.displayNameOf(uri)?.substringBeforeLast('.') ?: ""
        _config.value = LocalModelConfig()
        _supportVision.value = false
        _speculativeDecoding.value = false
        _accelerators.value = setOf(ModelBackend.GPU)
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(AiRes.string.ai_import_title),
            options = AppSheetOptions(
                // 标题栏左右为取消 / 确认导入。
                startAction = {
                    AppIconButton(
                        onClick = { onCancel() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(AiRes.string.ai_action_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        onClick = { onConfirm() },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(AiRes.string.ai_import_confirm),
                        )
                    }
                },
                // 与其它表单弹层统一：去掉弹层默认内外边距，留白交给内容控制。
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            content = { LocalModelImportSheetRoute(viewModel = this) },
        )
    }

    /**
     * 更新展示名称。
     *
     * @param value 名称
     * @author Joker.X
     */
    fun onNameChange(value: String) {
        _name.value = value
    }

    /**
     * 更新上下文长度。
     *
     * @param value 上下文长度
     * @author Joker.X
     */
    fun onMaxTokensChange(value: Float) {
        _config.update { it.copy(maxNumTokens = value.roundToInt()) }
    }

    /**
     * 更新 Top-K。
     *
     * @param value Top-K
     * @author Joker.X
     */
    fun onTopKChange(value: Float) {
        _config.update { it.copy(topK = value.roundToInt()) }
    }

    /**
     * 更新 Top-P。
     *
     * @param value Top-P
     * @author Joker.X
     */
    fun onTopPChange(value: Float) {
        _config.update { it.copy(topP = value) }
    }

    /**
     * 更新采样温度。
     *
     * @param value 温度
     * @author Joker.X
     */
    fun onTemperatureChange(value: Float) {
        _config.update { it.copy(temperature = value) }
    }

    /**
     * 更新是否支持图片输入。
     *
     * @param value 是否支持图片
     * @author Joker.X
     */
    fun onSupportVisionChange(value: Boolean) {
        _supportVision.value = value
    }

    /**
     * 更新是否支持投机解码。
     *
     * @param value 是否支持投机解码
     * @author Joker.X
     */
    fun onSpeculativeDecodingChange(value: Boolean) {
        _speculativeDecoding.value = value
    }

    /**
     * 切换某个兼容加速器的选中状态，至少保留一个。
     *
     * @param backend 加速器
     * @param selected 是否选中
     * @author Joker.X
     */
    fun onAcceleratorChange(backend: ModelBackend, selected: Boolean) {
        _accelerators.update { current ->
            val next = if (selected) current + backend else current - backend
            // 至少保留一个加速器。
            next.ifEmpty { setOf(backend) }
        }
    }

    /**
     * 确认导入并关闭弹层。
     *
     * @author Joker.X
     */
    fun onConfirm() {
        val target = uri ?: return onCancel()
        viewModelScope.launch {
            modelRepository.importModel(
                uri = target,
                displayName = _name.value,
                config = _config.value,
                supportVision = _supportVision.value,
                speculativeDecoding = _speculativeDecoding.value,
                accelerators = _accelerators.value.map { it.name.lowercase() },
            )
        }
        AppBottomSheetState.hide()
    }

    /**
     * 关闭弹层。
     *
     * @author Joker.X
     */
    fun onCancel() = AppBottomSheetState.hide()
}
