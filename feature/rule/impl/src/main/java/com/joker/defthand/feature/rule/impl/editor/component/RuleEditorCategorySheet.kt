package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import androidx.compose.foundation.layout.padding
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.resource.R as CoreRes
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
 * 类别编辑弹层的表单状态。
 *
 * 弹层由 `AppBottomSheetState` 在 Scaffold 域统一渲染，标题栏确认动作与内容不在同一组合位置，
 * 因此草稿放在共享状态里：内容写入、确认动作读取。
 *
 * @author Joker.X
 */
class RuleEditorCategorySheetForm {
    /** 类别名称。 */
    var name by mutableStateOf("")

    /** 类别键文本。 */
    var keyText by mutableStateOf("")

    /** 校验提示，非空时展示在字段下方。 */
    var error by mutableStateOf<String?>(null)
}

/**
 * 规则类别编辑弹层。
 *
 * 类别只是「名称前缀 → 归类」的映射，字段只有名称与键，用底部弹层承载比整页表单更轻。
 * 弹层交给项目统一的浮层宿主渲染，展示与关闭动画、Scaffold 归属都由宿主处理。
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
        // 进入编辑时把当前值写入草稿，之后的修改只落在草稿里
        val form = RuleEditorCategorySheetForm().apply {
            name = target?.name.orEmpty()
            keyText = target?.keyText.orEmpty()
        }
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(
                if (target?.originalKey == null) {
                    RuleRes.string.rule_editor_category_create
                } else {
                    RuleRes.string.rule_editor_category_edit
                },
            ),
            options = AppSheetOptions(
                outsideMargin = RuleEditorSheetMargins,
                insideMargin = RuleEditorSheetMargins,
                // 标题栏左右与「添加云端模型」弹层一致：左侧关闭、右侧确认，均带页面同等边距
                startAction = {
                    AppIconButton(
                        onClick = { AppBottomSheetState.hide() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(CoreRes.string.rule_editor_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        // 与项目其它表单弹层一致：确认始终可点。
                        // 名称留空不再当成错误拦住用户（很多人先只填编号）——
                        // 交给上层补一个默认名「类别 N」，与订阅/规则组/规则的新建行为统一。
                        onClick = {
                            onConfirm(form.name.trim(), form.keyText.trim())
                            AppBottomSheetState.hide()
                        },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_confirm),
                        )
                    }
                },
            ),
            content = { RuleEditorCategorySheetContent(form = form) },
        )
    }
}

/**
 * 类别编辑弹层内容。
 *
 * @param form 表单状态
 * @author Joker.X
 */
@Composable
private fun RuleEditorCategorySheetContent(form: RuleEditorCategorySheetForm) {
    RuleEditorSheetContent {
        item {
            AppInputView(
                value = form.name,
                onValueChange = { value -> form.name = value },
                title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_category_name),
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = form.keyText,
                onValueChange = { value -> form.keyText = value },
                title = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_category_key),
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        item {
            // 校验提示优先展示：名称是类别的唯一识别信息，缺失时必须说明
            val error = form.error
            if (error != null) {
                AppText(
                    text = error,
                    level = AppTextLevel.LABEL,
                    color = AppColors.error,
                )
            } else {
                // 类别键与名称前缀的关系说明，放在字段下方而不是塞进标签
                AppText(
                    text = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_category_prefix_hint),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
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
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorCategorySheetContent(
                form = RuleEditorCategorySheetForm().apply {
                    name = "开屏广告"
                    keyText = "0"
                },
            )
        }
    }
}
