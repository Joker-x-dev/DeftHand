package com.joker.defthand.feature.demo.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.demo.api.R.string as Label
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.feature.demo.impl.model.FormExample
import com.joker.defthand.feature.demo.impl.model.GuideDraft
import com.joker.defthand.feature.demo.impl.model.forSubmission
import com.joker.defthand.feature.demo.impl.model.guideErrors
import com.joker.defthand.feature.demo.impl.model.withSample
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 示例页的互斥操作入口。 */
internal enum class GuideAction : FormActionKey {
    /** 单次检查。 */
    Check,
    /** 外部会话。 */
    Session,
}

/** 表单组件示例仅在内存中保存，模拟业务提交和失败重试。 */
@HiltViewModel
internal class FormGuideViewModel @Inject constructor() :
    BaseFormViewModel<GuideDraft, FormExample, Map<Int, Int>>(emptyMap(), ::guideErrors) {
    /** 整页的一次性失败标志。 */
    private val failNext = MutableStateFlow(false)
    /** 故障模拟开关。 */
    val failure = failNext.asStateFlow()

    /** 故障模拟开关同样需要返回确认，避免直接丢弃尚未执行的测试设置。 */
    override val hasUnsavedChanges: Boolean
        get() = isDirty.value || failure.value

    /**
     * 更新独立控件草稿。
     * @param type 控件类型
     * @param sample 输入结果
     */
    fun edit(type: FormExample, sample: FieldSamples) {
        if (actionRunning.value) return
        form.update(draft.value.withSample(type, sample))
    }

    /**
     * 模拟一次有效提交失败。
     * @param enabled 是否开启
     */
    fun simulate(enabled: Boolean) {
        if (!saving.value && !actionRunning.value) failNext.value = enabled
    }

    /** 模拟可取消的后台检查，不改变保存基准。 */
    fun checkDraft() {
        launchFormAction(GuideAction.Check) {
            delay(3000)
            AppSnackbar.show(Label.form_checked)
        }
    }

    /** 模拟外部播放器发布的真实状态。 */
    private val sessionActive = MutableStateFlow(false)
    /** 模拟控制器持有的独立计时任务。 */
    private var sessionJob: Job? = null

    /** 启动立即返回，直到控制器发布结束状态才解除互斥。 */
    fun startSession() {
        launchExternalFormAction(
            key = GuideAction.Session,
            state = sessionActive,
            active = { it },
            start = {
                sessionActive.value = true
                sessionJob = viewModelScope.launch {
                    delay(5000)
                    sessionActive.value = false
                }
                true
            },
            stop = {
                sessionJob?.cancel()
                sessionActive.value = false
            },
        )
    }

    /** 重置表单时同时关闭故障模拟。 */
    override fun restore() {
        super.restore()
        simulate(false)
    }

    /**
     * @param snapshot 当前页面的控件集合
     * @return 剔除隐藏字段后的保存副本
     */
    override suspend fun persist(snapshot: GuideDraft): GuideDraft {
        delay(600)
        check(!failNext.value) { "模拟提交失败" }
        return snapshot.forSubmission()
    }

    /**
     * @param result 本次提交的结果
     */
    override fun onResult(result: Result<GuideDraft>) {
        simulate(false)
        showFormFeedback(result, Label.form_saved, Label.form_failed)
    }
}
