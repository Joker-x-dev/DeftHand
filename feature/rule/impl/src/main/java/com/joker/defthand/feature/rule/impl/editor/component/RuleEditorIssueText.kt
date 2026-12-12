package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef

/**
 * 把校验问题渲染为当前语言的提示文案。
 *
 * 校验器只产出资源 ID 与参数，字段名称以 [RuleEditorLabelRef] 形式占位；这里在组合上下文中
 * 先解析字段名称，再整体格式化，保证中英文都能得到完整句子而不需要给每种语言写一套校验逻辑。
 *
 * @return 当前语言下的提示文案
 * @author Joker.X
 */
@Composable
fun RuleEditorIssue.resolveText(): String {
    // map 是内联函数，lambda 仍处于组合上下文，可以直接调用 stringResource。
    val args = formatArgs.map { arg ->
        if (arg is RuleEditorLabelRef) {
            stringResource(arg.labelResId, *arg.args.toTypedArray())
        } else {
            arg
        }
    }
    return if (args.isEmpty()) {
        stringResource(messageResId)
    } else {
        stringResource(messageResId, *args.toTypedArray())
    }
}
