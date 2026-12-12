package com.joker.defthand.core.ui.component.section

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium as SpaceVerticalMediumValue
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import io.github.suqi8.coui.kmp.basic.SmallTitle
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 区块标题左右内边距。
 *
 * `SmallTitle` 默认左右各 28dp。这里传 16dp，与 `MiuixPageLazyColumn` 提供的 12dp 叠加后
 * 正好还原 Miuix 默认的 28dp 左右观感；垂直保留其默认 8dp。
 */
private val SectionHeadingInsideMargin = PaddingValues(horizontal = 16.dp, vertical = 0.dp)

/**
 * 带图标标题的内边距。
 *
 * 图标直接落在页面内容左缘，标题紧随其后，横向不再叠加 `SmallTitle` 的默认内边距；
 * 纵向保留 `SmallTitle` 默认的 8dp，保证有图标与无图标的标题行高一致。
 */
private val SectionHeadingWithIconInsideMargin = PaddingValues(
    horizontal = 0.dp,
    vertical = SpaceVerticalSmall,
)

/**
 * 页面区块标题。
 *
 * 标题复用 Miuix `SmallTitle` 的文字样式，抵消其默认左右内边距以与页面内容对齐，
 * 并在顶部叠加 `SpaceVerticalMedium` 区块间距，使标题与上一张卡片拉开距离；
 * 作为页面第一项时传入 `topSpacing = 0.dp`。
 *
 * 右侧动作支持三种形式：传入 `actionText` 使用默认主题色文本动作，传入 `actionResId` 使用资源文本动作，
 * 或传入 `action` 自定义控件覆盖；三者优先级为 `action` > `actionText` > `actionResId`。
 *
 * @param titleResId 区块标题资源 ID
 * @param modifier 修饰符
 * @param iconRes 标题左侧图标资源 ID；为空时不显示图标
 * @param actionResId 右侧文字动作资源 ID；为空且未提供 `actionText`、`action` 时不显示动作
 * @param onActionClick 右侧默认文字动作点击回调
 * @param topSpacing 标题顶部区块间距；默认 `SpaceVerticalMedium`，页面首项应传 `0.dp`
 * @param actionText 右侧文字动作文本；为空且未提供 `action` 时不显示动作
 * @param action 自定义右侧动作控件；提供时覆盖 `actionText` 与 `actionResId`
 * @author Joker.X
 */
@Composable
fun SectionHeading(
    @StringRes titleResId: Int,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    @StringRes actionResId: Int? = null,
    onActionClick: () -> Unit = {},
    topSpacing: Dp = SpaceVerticalMediumValue,
    actionText: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    SectionHeading(
        titleText = stringResource(titleResId),
        modifier = modifier,
        iconRes = iconRes,
        actionResId = actionResId,
        onActionClick = onActionClick,
        topSpacing = topSpacing,
        actionText = actionText,
        action = action,
    )
}

/**
 * 页面区块标题，标题为已解析文本。
 *
 * 适用于标题需要格式化参数的场景。
 *
 * @param titleText 区块标题文本
 * @param modifier 修饰符
 * @param iconRes 标题左侧图标资源 ID；为空时不显示图标
 * @param actionResId 右侧文字动作资源 ID；为空且未提供 `actionText`、`action` 时不显示动作
 * @param onActionClick 右侧默认文字动作点击回调
 * @param topSpacing 标题顶部区块间距；默认 `SpaceVerticalMedium`，页面首项应传 `0.dp`
 * @param actionText 右侧文字动作文本；为空且未提供 `action` 时不显示动作
 * @param action 自定义右侧动作控件；提供时覆盖 `actionText` 与 `actionResId`
 * @author Joker.X
 */
@Composable
fun SectionHeading(
    titleText: String,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    @StringRes actionResId: Int? = null,
    onActionClick: () -> Unit = {},
    topSpacing: Dp = SpaceVerticalMediumValue,
    actionText: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    AppRow(
        modifier = modifier.padding(top = topSpacing),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SectionHeadingTitle(titleText = titleText, iconRes = iconRes)
        when {
            action != null -> action()
            actionText != null -> SmallTitle(
                text = actionText,
                textColor = AppColors.primary,
                insideMargin = SectionHeadingInsideMargin,
            )

            actionResId != null -> SmallTitle(
                text = stringResource(actionResId),
                modifier = Modifier.clickable(
                    role = Role.Button,
                    onClick = onActionClick,
                ),
                textColor = AppColors.primary,
                insideMargin = SectionHeadingInsideMargin,
            )
        }
    }
}

/**
 * 区块标题本体。
 *
 * 无图标时沿用 `SmallTitle` 默认对齐；有图标时图标与页面内容左缘对齐，标题跟随其后，
 * 图标取标题同级文字色，保证两种形态的层级一致。
 *
 * @param titleText 区块标题文本
 * @param iconRes 标题左侧图标资源 ID；为空时不显示图标
 * @author Joker.X
 */
@Composable
private fun SectionHeadingTitle(titleText: String, @DrawableRes iconRes: Int?) {
    if (iconRes == null) {
        SmallTitle(
            text = titleText,
            insideMargin = SectionHeadingInsideMargin,
        )
        return
    }
    AppRow(fillMaxWidth = false) {
        CommonIcon(
            resId = iconRes,
            contentDescription = null,
            size = SizeIconCompact,
            tint = AppColors.onBackgroundVariant,
        )
        SpaceHorizontalSmall()
        SmallTitle(
            text = titleText,
            insideMargin = SectionHeadingWithIconInsideMargin,
        )
    }
}

/**
 * 区块标题浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun SectionHeadingPreview() {
    AppTheme {
        AppColumn {
            SectionHeading(
                titleText = "页面首项标题",
                topSpacing = 0.dp,
            )
            SectionHeading(
                titleText = "带图标的标题",
                iconRes = CoreRes.drawable.ic_tabler_adjustments_horizontal,
            )
            SectionHeading(
                titleText = "带右侧动作的标题",
                actionResId = android.R.string.ok,
                onActionClick = {},
            )
            SectionHeading(
                titleText = "带文本动作的标题",
                actionText = "占用 2.4 GB",
            )
        }
    }
}

/**
 * 区块标题深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun SectionHeadingPreviewDark() {
    AppTheme(darkTheme = true) {
        AppColumn {
            SectionHeading(
                titleText = "页面首项标题",
                topSpacing = 0.dp,
            )
            SectionHeading(
                titleText = "带图标的标题",
                iconRes = CoreRes.drawable.ic_tabler_adjustments_horizontal,
            )
            SectionHeading(
                titleText = "带右侧动作的标题",
                actionResId = android.R.string.ok,
                onActionClick = {},
            )
            SectionHeading(
                titleText = "带文本动作的标题",
                actionText = "占用 2.4 GB",
            )
        }
    }
}
