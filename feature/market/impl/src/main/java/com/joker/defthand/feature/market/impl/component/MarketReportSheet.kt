package com.joker.defthand.feature.market.impl.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppWindowDropdownPreference
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 举报草稿，原因顺序与服务端枚举一致。
 * @property reasonIndex 受控下拉选项，默认首项
 * @property content 可选说明
 */
internal data class MarketReportForm(val reasonIndex: Int = 0, val content: String = "") {
    /** @return 去掉首尾空白的说明，空内容不提交 */
    fun description(): String? = content.trim().ifBlank { null }
}

/**
 * 方案举报弹层。
 *
 * 只包含举报原因与补充说明两个字段：原因用下拉选择，说明用多行输入；
 * 标题栏左侧关闭、右侧保存，保存时把表单交给详情页提交。
 *
 * @author Joker.X
 */
object MarketReportSheet {

    /**
     * 展示举报弹层。
     *
     * @param onSubmit 提交回调，参数为举报原因值与补充说明
     * @author Joker.X
     */
    fun show(onSubmit: (reason: Int, content: String?) -> Unit) {
        showAppFormBottomSheet(
            title = AppBottomSheetState.resolveString(MarketRes.string.market_report_title),
            initial = MarketReportForm(),
            validator = { emptyMap<Unit, Unit>() },
            scrollFeedback = true,
            onConfirm = { onSubmit(it.reasonIndex, it.description()) },
        ) { form, _, edit -> reportFields(form, edit) }
    }
}

/**
 * @param form 当前举报草稿
 * @param edit 更新当前会话
 */
private fun LazyListScope.reportFields(form: MarketReportForm, edit: (MarketReportForm) -> Unit) {
    animatedPageItem("reason") {
        AppFormGroup {
            item {
                AppWindowDropdownPreference(
                    title = stringResource(MarketRes.string.market_report_reason),
                    items = listOf(
                        stringResource(MarketRes.string.market_report_reason_violation),
                        stringResource(MarketRes.string.market_report_reason_infringe),
                        stringResource(MarketRes.string.market_report_reason_broken),
                        stringResource(MarketRes.string.market_report_reason_duplicate),
                        stringResource(MarketRes.string.market_report_reason_other),
                    ),
                    selectedIndex = form.reasonIndex,
                    onSelectedIndexChange = { edit(form.copy(reasonIndex = it)) },
                )
            }
        }
    }
    animatedPageItem("content") {
        AppInputView(
            value = form.content,
            onValueChange = { edit(form.copy(content = it)) },
            modifier = Modifier.fillMaxWidth(),
            title = stringResource(MarketRes.string.market_report_content),
            singleLine = false,
        )
    }
}

/** 举报表单浅色与深色预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun MarketReportSheetPreview() {
    AppTheme {
        AppFormBottomSheet(scrollFeedback = true) { reportFields(MarketReportForm()) {} }
    }
}
