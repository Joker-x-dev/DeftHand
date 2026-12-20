package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.feature.demo.impl.model.FormExample
import com.joker.defthand.feature.demo.impl.model.guideErrors
import com.joker.defthand.feature.demo.impl.viewmodel.FormGuideViewModel
import com.joker.defthand.feature.demo.api.R.string as Label

/**
 * 表单组件目录入口。
 * @param viewModel 表单示例会话
 */
@Composable
internal fun FormGuideRoute(viewModel: FormGuideViewModel = hiltViewModel()) {
    // 整页示例草稿
    val samples by viewModel.draft.collectAsState()
    // 首次提交后展示校验结果
    val errors by viewModel.errors.collectAsState()
    // 未保存的内容触发退出确认
    val dirty by viewModel.isDirty.collectAsState()
    // 提交期间阻止重复保存
    val saving by viewModel.saving.collectAsState()
    // 一次性失败开关
    val failure by viewModel.failure.collectAsState()
    // 当前等待确认的重置或放弃操作
    val confirmation by viewModel.confirmation.collectAsState()
    FormGuideScreen(
        samples = samples,
        errors = errors,
        confirmation = confirmation,
        dirty = dirty,
        saving = saving,
        failure = failure,
        onEdit = viewModel::edit,
        onSimulate = viewModel::simulate,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = {
            // 保存同步产生错误，直接读取本次结果，避免使用上次重组的错误集合。
            viewModel.save()?.let { type ->
                guideErrorIndex(viewModel.draft.value, type, viewModel.errors.value[type]?.keys?.firstOrNull())
            }
        },
    )
}

/**
 * 表单示例页。
 * @param samples 控件草稿
 * @param errors 控件及其子字段错误
 * @param confirmation 当前等待确认的重置或放弃操作
 * @param dirty 是否有未保存的修改
 * @param saving 是否正在保存
 * @param failure 是否模拟失败
 * @param onEdit 更新控件值
 * @param onSimulate 设置故障模拟
 * @param onBackRequest 返回请求
 * @param onResetRequest 重置请求
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置表单
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 保存整页并返回首错
 */
@Composable
private fun FormGuideScreen(
    samples: Map<FormExample, FieldSamples> = emptyMap(),
    errors: Map<FormExample, Map<Int, Int>> = emptyMap(),
    confirmation: FormConfirmation = FormConfirmation.None,
    dirty: Boolean = false,
    saving: Boolean = false,
    failure: Boolean = false,
    onEdit: (FormExample, FieldSamples) -> Unit = { _, _ -> },
    onSimulate: (Boolean) -> Unit = {},
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> Int? = { null },
) {
    AppFormScaffold(
        title = stringResource(Label.guide_form),
        saving = saving,
        dirty = dirty || failure,
        confirmation = confirmation,
        onBackRequest = onBackRequest,
        onSave = onSave,
        onResetRequest = onResetRequest,
        onConfirmDiscard = onConfirmDiscard,
        onConfirmReset = onConfirmReset,
        onDismissConfirmation = onDismissConfirmation,
    ) {
        formGuideContent(samples, errors, saving, failure, onEdit, onSimulate)
    }
}

/**
 * 按控件类型展示独立示例，底部弹层复用相同的控件声明。
 * @param samples 控件草稿
 * @param errors 控件及其子字段错误
 * @param saving 是否正在保存
 * @param failure 是否模拟失败
 * @param onEdit 更新控件值
 * @param onSimulate 设置故障模拟
 */
private fun LazyListScope.formGuideContent(
    samples: Map<FormExample, FieldSamples>,
    errors: Map<FormExample, Map<Int, Int>>,
    saving: Boolean,
    failure: Boolean,
    onEdit: (FormExample, FieldSamples) -> Unit,
    onSimulate: (Boolean) -> Unit,
) {
    FormExample.pageFields.forEach { type ->
        val sample = samples[type] ?: FieldSamples()
        val issues = errors[type].orEmpty()
        if (type == FormExample.REPEAT) {
            repeatedInputs(sample, issues, !saving) { onEdit(type, it) }
        } else {
            item(key = type.name) {
                FormExampleContent(type, sample, issues, !saving, showTitle = true) { onEdit(type, it) }
            }
        }
    }
    item(key = "sheet-title") { SectionHeading(Label.form_sheet_title) }
    item(key = "sheet-editor") {
        val focus = LocalFocusManager.current
        val type = FormExample.MIXED
        val title = stringResource(type.title)
        val draft = samples[type]
        AppCard {
            AppArrowPreference(
                title = title,
                summary = stringResource(if (draft == null) Label.form_sheet_hint else Label.form_sheet_applied),
                enabled = !saving,
                onClick = {
                    focus.clearFocus()
                    showFormExample(type, title, draft ?: FieldSamples()) { onEdit(type, it) }
                },
            )
        }
    }
    item(key = "actions") { SectionHeading(Label.form_actions) }
    item(key = "failure") {
        AppCard {
            AppSwitchPreference(
                title = stringResource(Label.form_sim_fail),
                checked = failure,
                enabled = !saving,
                onCheckedChange = onSimulate,
            )
        }
    }
}

/**
 * 动态行按展示位置定位，后续字段偏移随行数变化。
 * @param samples 当前页面草稿
 * @param type 首错控件
 * @param field 首错字段的稳定标识
 * @return 不含边缘占位的正文下标
 */
internal fun guideErrorIndex(samples: Map<FormExample, FieldSamples>, type: FormExample, field: Int?): Int {
    val fields = FormExample.pageFields
    val index = fields.indexOf(type)
    val repeat = fields.indexOf(FormExample.REPEAT)
    val rows = samples[FormExample.REPEAT]?.rows ?: return index
    return when {
        index < repeat -> index
        index == repeat -> index + rows.keys.indexOf(field).coerceAtLeast(0)
        else -> index + rows.size - 1
    }
}

/** 双列、动态输入组与顶部保存操作。 */
@ScreenPreview
@Preview(locale = "zh-rCN", widthDp = 390, heightDp = 3000)
@Composable
private fun FormGuidePreview() {
    AppTheme {
        FormGuideScreen(
            samples = mapOf(FormExample.REPEAT to FieldSamples(rows = mapOf(1 to "示例文本", 2 to ""))),
        )
    }
}

/** 窄屏深色校验预览。 */
@ScreenPreviewDark
@Preview(locale = "zh-rCN", widthDp = 340, heightDp = 1500)
@Composable
private fun FormGuideDarkPreview() {
    AppTheme(darkTheme = true) {
        val samples = mapOf(
            FormExample.RANGE to FieldSamples(lower = "50", upper = "20"),
            FormExample.REPEAT to FieldSamples(rows = mapOf(1 to "示例", 2 to "示例")),
            FormExample.DROPDOWN to FieldSamples(flag = true),
        )
        FormGuideScreen(samples = samples, errors = guideErrors(samples))
    }
}
