package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 类别编辑弹层的编辑对象。
 *
 * @param originalKey 编辑前的类别键，为空表示新建
 * @param name 类别名称
 * @param keyText 类别键文本
 * @author Joker.X
 */
data class RuleEditorCategoryTarget(
    val originalKey: Int?,
    val name: String,
    val keyText: String,
)

/**
 * 类别弹层的不可变草稿。
 *
 * @param name 类别名称
 * @param keyText 类别键文本
 * @author Joker.X
 */
internal data class RuleEditorCategoryDraft(
    val name: String,
    val keyText: String,
)

/**
 * 类别弹层字段错误，按表单条目顺序参与首错定位。
 *
 * @author Joker.X
 */
internal enum class RuleEditorCategoryError {
    /** 编辑已有类别时名称不能为空。 */
    NAME_REQUIRED,

    /** 类别键不是整数。 */
    KEY_INVALID,
}

/**
 * 规则类别编辑弹层。
 *
 * 类别只是「名称前缀 → 归类」的映射，字段只有名称与键，用底部弹层承载比整页表单更轻。
 * 确认通过子表单校验后才回填，关闭弹层不修改页面草稿。
 *
 * @author Joker.X
 */
object RuleEditorCategorySheet {

    /**
     * 展示类别编辑弹层。
     *
     * @param target 编辑对象，为空表示新建
     * @param onConfirm 确认回调，参数为名称与类别键
     * @author Joker.X
     */
    fun show(
        target: RuleEditorCategoryTarget?,
        onConfirm: (name: String, keyText: String) -> Unit,
    ) {
        val editing = target?.originalKey != null
        val initial = RuleEditorCategoryDraft(
            name = target?.name.orEmpty(),
            keyText = target?.keyText.orEmpty(),
        )
        showAppFormBottomSheet(
            title = AppBottomSheetState.resolveString(
                if (editing) RuleRes.string.rule_editor_category_edit else RuleRes.string.rule_editor_category_create,
            ),
            initial = initial,
            validator = { draft -> validateCategory(draft, editing) },
            // 名称与类别键同处一个表单条目，首错统一定位到该条目
            errorIndex = { 0 },
            onConfirm = { draft -> onConfirm(draft.name.trim(), draft.keyText.trim()) },
        ) { draft, errors, edit ->
            categoryInputs(
                draft = draft,
                errors = errors,
                editing = editing,
                edit = edit,
            )
        }
    }
}

/**
 * 类别编辑弹层错误态浅色 + 深色预览，覆盖名称必填与键非法错误展示。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorCategorySheetErrorPreview() {
    AppTheme {
        AppFormBottomSheet {
            categoryInputs(
                draft = RuleEditorCategoryDraft(name = "", keyText = "abc"),
                errors = mapOf(
                    0 to RuleEditorCategoryError.NAME_REQUIRED,
                    1 to RuleEditorCategoryError.KEY_INVALID,
                ),
                editing = false,
                edit = {},
            )
        }
    }
}

/**
 * 校验类别草稿，返回条目下标到字段错误的映射。
 *
 * @param draft 表单草稿
 * @param editing 是否编辑已有类别
 * @return 字段错误集合
 * @author Joker.X
 */
internal fun validateCategory(
    draft: RuleEditorCategoryDraft,
    editing: Boolean,
): Map<Int, RuleEditorCategoryError> = buildMap {
    // 新建允许名称留空，由上层补默认名；编辑时名称是唯一识别信息，必须填写
    if (editing && draft.name.isBlank()) put(0, RuleEditorCategoryError.NAME_REQUIRED)
    if (draft.keyText.isNotBlank() && draft.keyText.trim().toIntOrNull() == null) {
        put(1, RuleEditorCategoryError.KEY_INVALID)
    }
}

/**
 * 类别弹层输入项，名称与类别键纵向排列并各自占满整行，错误直接显示在对应输入框下方。
 *
 * @param draft 表单草稿
 * @param errors 字段错误
 * @param editing 是否编辑已有类别
 * @param edit 修改草稿
 * @author Joker.X
 */
private fun LazyListScope.categoryInputs(
    draft: RuleEditorCategoryDraft,
    errors: Map<Int, RuleEditorCategoryError>,
    editing: Boolean,
    edit: (RuleEditorCategoryDraft) -> Unit,
) {
    item(key = "category-inputs") {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
            AppInputView(
                value = draft.name,
                onValueChange = { value -> edit(draft.copy(name = value)) },
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(RuleRes.string.rule_editor_category_name),
                required = editing,
                showClearButton = true,
                errorMessage = when (errors[0]) {
                    RuleEditorCategoryError.NAME_REQUIRED -> stringResource(RuleRes.string.rule_editor_category_name_required)
                    else -> ""
                },
                trailingIcon = {
                    AppInfoTooltip(
                        text = stringResource(RuleRes.string.rule_editor_category_prefix_hint),
                        showArrow = false,
                    )
                },
            )
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppStepperPreference(
                        value = draft.keyText.toIntOrNull() ?: 0,
                        onValueChange = { value -> edit(draft.copy(keyText = value.toString())) },
                        title = stringResource(RuleRes.string.rule_editor_category_key),
                        minValue = 0,
                    )
                }
                AppFormFieldError(
                    when (errors[1]) {
                        RuleEditorCategoryError.KEY_INVALID -> stringResource(RuleRes.string.rule_editor_category_key_invalid)
                        else -> null
                    },
                )
            }
        }
    }
}

/**
 * 类别编辑弹层浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorCategorySheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            categoryInputs(
                draft = RuleEditorCategoryDraft(name = "开屏广告", keyText = "0"),
                errors = emptyMap(),
                editing = true,
                edit = {},
            )
        }
    }
}
