package com.joker.defthand.feature.rule.api.preview

import androidx.compose.runtime.Immutable
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.preview.RuleSubsPreviewData
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleAppRow

/**
 * 订阅详情预览输入。
 *
 * 订阅详情页同时需要一份订阅与一份应用行列表，而 Compose 只允许单个
 * `@PreviewParameter`，因此把两者合并为一个输入类型，保证浅色与深色预览
 * 使用同一组数据。
 *
 * @param subscription 订阅样本
 * @param appRows 订阅内「应用规则」标签页的应用行
 * @author Joker.X
 */
@Immutable
data class SubsDetailPreviewState(
    val subscription: RawSubscription,
    val appRows: List<RuleAppRow>,
)

/**
 * 订阅详情预览参数提供者。
 *
 * 覆盖「完整订阅 + 应用行列表」与「空订阅 + 空列表」两种输入，
 * 分别驱动详情页的有内容与空态分支。
 *
 * @author Joker.X
 */
class SubsDetailPreviewStateParameterProvider :
    PreviewParameterProvider<SubsDetailPreviewState> {

    /** 完整订阅与空订阅两组稳定输入。 */
    override val values: Sequence<SubsDetailPreviewState>
        get() = sequenceOf(
            SubsDetailPreviewState(
                subscription = RuleSubsPreviewData.fullSubscription,
                appRows = previewAppRows,
            ),
            SubsDetailPreviewState(
                subscription = RuleSubsPreviewData.emptySubscription,
                appRows = emptyList(),
            ),
        )
}
