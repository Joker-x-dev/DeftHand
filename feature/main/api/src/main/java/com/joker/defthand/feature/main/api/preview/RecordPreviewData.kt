package com.joker.defthand.feature.main.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.main.api.model.RecordMacroRow
import com.joker.defthand.feature.record.api.preview.previewCategories

/**
 * 录制模式业务数据的静态样本。
 *
 * 录制模式页面的默认状态没有分类与宏，直接以默认值预览只会显示空列表；
 * 因此复用悬浮窗已有的一组分类样本，并给出对应的宏条目，构造「有数据」与「空列表」两种输入。
 * 条目中的步数与时长与真实映射口径一致（时长按各步骤历时向上取整到秒）。
 *
 * @author Joker.X
 */

/** 已存在分类与宏、宏服务开启的页面状态。 */
val previewRecordPopulated = RecordPreviewData(
    serviceEnabled = true,
    categories = previewCategories,
    macros = listOf(
        RecordMacroRow(
            id = "1",
            name = "签到领取",
            categoryId = "work",
            categoryName = "办公",
            stepCount = 3,
            durationSeconds = 2,
            enabled = true,
        ),
        RecordMacroRow(
            id = "2",
            name = "每日任务",
            categoryId = "game",
            categoryName = "游戏",
            stepCount = 1,
            durationSeconds = 1,
            enabled = true,
        ),
        // 无分类的全局宏，用于验证分类标签回退为「全部」。
        RecordMacroRow(
            id = "3",
            name = "自动翻页",
            categoryId = "all",
            categoryName = null,
            stepCount = 1,
            durationSeconds = 0,
            enabled = false,
        ),
    ),
)

/** 未创建任何宏的页面状态。 */
val previewRecordEmpty = RecordPreviewData(
    serviceEnabled = false,
    categories = emptyList(),
    macros = emptyList(),
)

/**
 * 录制模式业务数据。
 *
 * 服务开关、分类、筛选与宏条目各自独立暴露，由 ViewModel 组合维护，
 * Preview 按组合对象构造静态输入。
 *
 * @param serviceEnabled 宏服务总开关
 * @param categories 用户自建分类
 * @param categoryFilter 当前选中的分类标识，默认为「全部」
 * @param macros 全部宏条目
 * @author Joker.X
 */
data class RecordPreviewData(
    val serviceEnabled: Boolean = false,
    val categories: List<RecordCategory> = emptyList(),
    val categoryFilter: String = RecordMacroState.ALL_CATEGORY_ID,
    val macros: List<RecordMacroRow> = emptyList(),
)

/**
 * 录制模式预览数据提供者。
 *
 * 覆盖有宏与无宏两种状态，使预览能同时验证列表区与空态提示。
 *
 * @author Joker.X
 */
class RecordPreviewDataProvider : PreviewParameterProvider<RecordPreviewData> {

    /** 有宏与无宏两组稳定输入。 */
    override val values: Sequence<RecordPreviewData>
        get() = sequenceOf(
            previewRecordPopulated,
            previewRecordEmpty,
        )
}

/**
 * 宏列表项预览参数提供者。
 *
 * 覆盖「有分类/已启用」与「全局分类/未启用」两种形态，
 * 供宏卡片预览校验分类行的显隐分支与摘要中的状态文案。
 *
 * @author Joker.X
 */
class RecordMacroRowPreviewParameterProvider : PreviewParameterProvider<RecordMacroRow> {

    /** 有分类已启用与全局分类未启用两组输入。 */
    override val values: Sequence<RecordMacroRow>
        get() = sequenceOf(
            previewRecordPopulated.macros.first(),
            previewRecordPopulated.macros.last(),
        )
}
