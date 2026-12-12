package com.joker.defthand.feature.rule.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleAppRow

/**
 * 应用行预览数据。
 *
 * 应用列表页与订阅详情「应用规则」标签页共用同一套应用行模型，预览数据定义在此，
 * 不参与运行时数据链路。
 *
 * @author Joker.X
 */
val previewAppRows: List<RuleAppRow> = listOf(
    RuleAppRow(
        appId = "com.tencent.mm",
        name = "微信",
        globalGroups = 3,
        appGroups = 22,
        checked = true,
        isSystem = false,
        installed = true,
        mtime = 0L,
    ),
    RuleAppRow(
        appId = "com.tencent.mobileqq",
        name = "QQ",
        globalGroups = 3,
        appGroups = 25,
        checked = true,
        whitelisted = true,
        isSystem = false,
        installed = true,
        mtime = 0L,
    ),
    RuleAppRow(
        appId = "com.android.settings",
        name = "设置",
        globalGroups = 3,
        appGroups = 0,
        checked = false,
        isSystem = true,
        installed = true,
        mtime = 0L,
    ),
)

/**
 * 应用行预览参数提供者。
 *
 * 覆盖正常列表、单条数据与空列表三种输入，供应用列表与订阅应用标签页复用。
 *
 * @author Joker.X
 */
class RuleAppPreviewParameterProvider : PreviewParameterProvider<List<RuleAppRow>> {

    /** 正常列表、单条数据与空列表三组稳定输入。 */
    override val values: Sequence<List<RuleAppRow>>
        get() = sequenceOf(
            previewAppRows,
            listOf(previewAppRows.first()),
            emptyList(),
        )
}
