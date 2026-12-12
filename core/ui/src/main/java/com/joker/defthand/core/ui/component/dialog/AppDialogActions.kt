package com.joker.defthand.core.ui.component.dialog

import androidx.compose.ui.unit.dp
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogState
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogDefaults

/**
 * 对话框默认参数。
 *
 * 按钮文案、面板宽度与宽屏最大宽度统一从项目常量与 COUI 默认值读取，六个语义对话框共用。
 *
 * @author Joker.X
 */
object AppDialogDefaults {

    /** 默认确认按钮文案，取 [AppDialogState.DefaultConfirmText]。 */
    const val ConfirmText: String = AppDialogState.DefaultConfirmText

    /** 默认取消按钮文案，取 [AppDialogState.DefaultCancelText]。 */
    const val CancelText: String = AppDialogState.DefaultCancelText

    /** 单列对话框最大宽度，取 COUI [DialogDefaults.MaxWidth]（360dp）。 */
    val MaxWidth = DialogDefaults.MaxWidth

    /** 宽屏双列对话框最大宽度 560dp。 */
    val WideMaxWidth = 560.dp
}

/**
 * COUI 按钮栏的三位角色。
 *
 * COUI 按钮栏按角色排版：横向依次为 negative、neutral、positive，纵向依次为
 * neutral、positive、negative；角色映射在对话框封装内统一完成。
 *
 * @param negative 取消位按钮
 * @param positive 确认位按钮
 * @param neutral 危险操作位按钮
 * @author Joker.X
 */
internal class DialogBarActions(
    val negative: DialogButtonBarAction?,
    val positive: DialogButtonBarAction?,
    val neutral: DialogButtonBarAction?,
)

/**
 * 将项目按钮配置映射为 COUI 按钮栏角色。
 *
 * 普通操作把 isPrimary 按钮放在 positive 位、其余按钮依次放入 negative 与 neutral；
 * 危险操作没有 primary 按钮，确认按钮落在 neutral 位并使用错误色，取消固定在 negative 位。
 *
 * @param actions 按钮配置列表
 * @param destructive 确认操作是否为危险操作
 * @return 按钮栏角色配置
 * @author Joker.X
 */
internal fun buildDialogBarActions(
    actions: List<AppDialogAction>,
    destructive: Boolean,
): DialogBarActions {
    if (actions.isEmpty()) return DialogBarActions(negative = null, positive = null, neutral = null)
    if (destructive) {
        // 危险操作由 COUI 的 neutral 位承载错误色，取消固定在 negative 位。
        return if (actions.size == 1) {
            DialogBarActions(
                negative = null,
                positive = null,
                neutral = actions.single().toBarAction(recommended = false),
            )
        } else {
            DialogBarActions(
                negative = actions.first().toBarAction(recommended = false),
                positive = null,
                neutral = actions.last().toBarAction(recommended = false),
            )
        }
    }
    if (actions.size == 1) {
        return DialogBarActions(
            negative = null,
            positive = actions.single().toBarAction(recommended = true),
            neutral = null,
        )
    }
    val primary = actions.firstOrNull { it.isPrimary } ?: actions.last()
    val others = actions.filter { it !== primary }
    return DialogBarActions(
        negative = others.getOrNull(0)?.toBarAction(recommended = false),
        positive = primary.toBarAction(recommended = primary.isPrimary),
        neutral = others.getOrNull(1)?.toBarAction(recommended = false),
    )
}

/**
 * 将单个项目按钮配置映射为 COUI 按钮栏动作。
 *
 * @param recommended 是否作为推荐操作展示为主色胶囊
 * @return COUI 按钮栏动作
 * @author Joker.X
 */
internal fun AppDialogAction.toBarAction(recommended: Boolean): DialogButtonBarAction = DialogButtonBarAction(
    text = text,
    enabled = enabled,
    recommended = recommended,
    onClick = onClick,
)
