package com.joker.defthand.feature.rule.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.TriggerRecordRow

/**
 * 触发记录预览数据。
 *
 * 触发记录页按列表是否为空在成功态与空态之间切换，因此预览以「记录列表」为输入，
 * 由列表内容驱动状态分支，同时覆盖多条、单条与空列表三种情形。
 *
 * @author Joker.X
 */

/** 预览用触发记录，覆盖全局规则、应用规则与无规则名三种展示分支。 */
val previewTriggerRecords: List<TriggerRecordRow> = listOf(
    TriggerRecordRow(
        id = 1,
        subsId = 9L,
        groupKey = 0,
        global = true,
        appId = "com.tencent.mm",
        appName = "微信",
        groupName = "开屏广告",
        ruleName = "跳过启动广告",
        ctime = 1_760_000_000_000L,
    ),
    TriggerRecordRow(
        id = 2,
        subsId = 9L,
        groupKey = 3,
        global = false,
        appId = "com.taobao.taobao",
        appName = "淘宝",
        groupName = "首页弹窗",
        ruleName = "关闭更新提示",
        ctime = 1_759_999_000_000L,
    ),
    TriggerRecordRow(
        id = 3,
        subsId = 9L,
        groupKey = 1,
        global = false,
        appId = "com.xingin.xhs",
        appName = "小红书",
        groupName = "青少年模式",
        ruleName = null,
        ctime = 1_759_998_000_000L,
    ),
)

/**
 * 触发记录预览参数提供者。
 *
 * 多条记录、单条记录与空列表三组输入分别驱动成功态与空态分支。
 *
 * @author Joker.X
 */
class TriggerRecordPreviewParameterProvider : PreviewParameterProvider<List<TriggerRecordRow>> {

    /** 多条、单条与空列表三组稳定输入。 */
    override val values: Sequence<List<TriggerRecordRow>>
        get() = sequenceOf(
            previewTriggerRecords,
            listOf(previewTriggerRecords.first()),
            emptyList(),
        )
}
