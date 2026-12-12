package com.joker.defthand.feature.market.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 举报表单状态。
 *
 * 弹层标题栏的保存在内容之外，原因与补充说明因此放在共享状态里：
 * 内容写入、标题栏动作读取。
 *
 * @author Joker.X
 */
private class MarketReportForm {
    /** 选中的举报原因下标，与服务端原因值一一对应。 */
    var reasonIndex by mutableStateOf(0)

    /** 补充说明。 */
    var content by mutableStateOf("")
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
        val form = MarketReportForm()
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(MarketRes.string.market_report_title),
            options = AppSheetOptions(
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
                // 表单弹层固定为左侧关闭、右侧保存，与添加云端模型等表单弹层一致。
                startAction = {
                    AppIconButton(
                        onClick = { AppBottomSheetState.hide() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(MarketRes.string.market_report_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        onClick = {
                            onSubmit(form.reasonIndex, form.content.trim().ifBlank { null })
                            AppBottomSheetState.hide()
                        },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(MarketRes.string.market_report_submit),
                        )
                    }
                },
            ),
            content = { MarketReportSheetContent(form = form) },
        )
    }
}

/**
 * 举报表单内容。
 *
 * @param form 表单状态
 * @author Joker.X
 */
@Composable
private fun MarketReportSheetContent(form: MarketReportForm) {
    val settings = LocalAppSettings.current
    // 举报原因是服务端固定的提交枚举，顺序与取值一一对应。
    val reasons = listOf(
        stringResource(MarketRes.string.market_report_reason_violation),
        stringResource(MarketRes.string.market_report_reason_infringe),
        stringResource(MarketRes.string.market_report_reason_broken),
        stringResource(MarketRes.string.market_report_reason_duplicate),
        stringResource(MarketRes.string.market_report_reason_other),
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            // 举报原因是弹层内的设置行，分组卡片统一使用弹层次级容器底色。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                WindowDropdownPreference(
                    title = stringResource(MarketRes.string.market_report_reason),
                    items = reasons,
                    selectedIndex = form.reasonIndex,
                    onSelectedIndexChange = { index -> form.reasonIndex = index },
                )
            }
        }
        item {
            // 补充说明使用多行卡片式输入，卡片自带头部标题与内边距。
            AppInputView(
                value = form.content,
                onValueChange = { value -> form.content = value },
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(MarketRes.string.market_report_content),
                singleLine = false,
            )
        }
    }
}

/**
 * 举报弹层浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun MarketReportSheetPreview() {
    AppTheme {
        MarketReportSheetContent(form = MarketReportForm())
    }
}
