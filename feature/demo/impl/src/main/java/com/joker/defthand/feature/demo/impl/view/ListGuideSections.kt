package com.joker.defthand.feature.demo.impl.view

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.AppListGroupScope
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 使用 COUI 设置分组标题承载标题，标题与卡片共用稳定键并在同一列内紧邻排列。
 *
 * 标题自身上下各 8dp，标题到卡片 8dp；分组底部补 4dp 后与列表默认 12dp 间距合计 16dp，
 * 加上下一标题顶部 8dp，卡片到下一标题文字共 24dp。
 * @param key 页面内唯一的分组键
 * @param titleResId 分组标题
 * @param endWidget 标题右侧控件，内容右缘与卡片内容右缘对齐
 * @param content 卡片内的列表行
 */
internal fun LazyListScope.guideListSection(
    key: String,
    @StringRes titleResId: Int,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
    content: AppListGroupScope.() -> Unit,
) {
    animatedPageItem(key) {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(
                title = stringResource(titleResId),
                endWidget = endWidget,
            )
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup(content = content)
            }
        }
    }
}

/**
 * 警告使用语义标签，标题与正文仍由列表行排版。
 * @param title 提示主题
 * @param summary 操作影响
 * @param tag 风险级别
 */
@Composable
internal fun GuideWarningCard(title: String, summary: String, tag: String) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppBasicComponent(
            title = title,
            summary = summary,
            endActions = { AppTag(text = tag, tone = AppTagTone.WARNING) },
        )
    }
}

/**
 * 只读文本支持长按选择，长文本不截断。
 * @param text 可选择的完整文本
 */
@Composable
internal fun GuideTextCard(text: String) {
    AppCard(modifier = Modifier.fillMaxWidth(), insideMargin = AppBasicComponentDefaults.InsideMargin) {
        SelectionContainer {
            AppText(text = text, level = AppTextLevel.SECONDARY, color = AppColors.onSurface)
        }
    }
}

/**
 * 行尾短文本与预览调参使用相同字号和语义颜色。
 * @param value 状态或数值
 * @param color 文本语义颜色，默认次要文本色
 */
@Composable
internal fun GuideTrailingValue(value: String, color: Color = AppColors.onSurfaceSecondary) {
    AppText(
        text = value,
        level = AppTextLevel.CAPTION,
        color = color,
    )
}

/**
 * 编号步骤统一使用起始数字说明动作顺序。
 * @param key 行稳定键
 * @param index 步骤序号
 * @param titleResId 步骤标题
 * @param summaryResId 步骤说明
 */
internal fun AppListGroupScope.guideStepRow(
    key: String,
    index: Int,
    @StringRes titleResId: Int,
    @StringRes summaryResId: Int,
) {
    item(key = key) {
        AppBasicComponent(
            title = stringResource(titleResId),
            summary = stringResource(summaryResId),
            startAction = { AppText(text = index.toString(), level = AppTextLevel.SECONDARY) },
        )
    }
}
