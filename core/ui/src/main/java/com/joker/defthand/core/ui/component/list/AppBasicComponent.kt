package com.joker.defthand.core.ui.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.containerNavigationOrNull
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.BasicComponentColors
import io.github.suqi8.coui.kmp.basic.BasicComponentDefaults
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用统一列表行。
 *
 * 行高、点击反馈、按压蒙层、卡片组行位置与起始内容对齐规则全部由 COUI [BasicComponent] 负责；
 * 封装层不叠加底色、分隔线或额外内边距。标题与摘要字号沿用 COUI 的 headlineXS 与 bodyS，
 * 即项目令牌 [com.joker.defthand.core.designsystem.theme.AppTextStyles.headline1] 与
 * [com.joker.defthand.core.designsystem.theme.AppTextStyles.footnote1]；这两级字号同时参与起始图标
 * 的多行对齐计算，封装层不另行覆盖，避免行高与图标位置漂移。
 *
 * @param title 行标题，为空时不展示标题
 * @param summary 行摘要，为空时不展示摘要
 * @param modifier 修饰符
 * @param titleColor 标题颜色覆盖，为空时使用 [BasicComponentDefaults.titleColor]
 * @param summaryColor 摘要颜色覆盖，为空时使用 [BasicComponentDefaults.summaryColor]
 * @param startAction 行首内容，通常为图标
 * @param endActions 行尾内容槽，可放置数值、开关或操作入口
 * @param bottomAction 行底部追加内容，位于标题区下方
 * @param insideMargin 行内边距，默认 [AppBasicComponentDefaults.InsideMargin]
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 整行点击回调，为空时整行不可点击
 * @param role 无障碍语义角色
 * @param enabled 整行是否可交互，默认可用
 * @param selected 是否选中当前行
 * @param startBadge 行首图标是否显示红点
 * @param endBadgeCount 行尾徽标，空值隐藏，零为红点，正数为计数
 * @param endIcon 行尾操作前的图标
 * @author Joker.X
 */
@Composable
fun AppBasicComponent(
    title: String? = null,
    summary: String? = null,
    modifier: Modifier = Modifier,
    titleColor: Color? = null,
    summaryColor: Color? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    startBadge: Boolean = false,
    endIcon: (@Composable () -> Unit)? = null,
    endBadgeCount: Int? = null,
    containerTransform: Boolean = false,
) {
    val navigation = containerNavigationOrNull(containerTransform, onClick)
    BasicComponent(
        modifier = modifier.then(navigation?.modifier ?: Modifier),
        title = title,
        titleColor = BasicComponentDefaults.titleColor().withColor(titleColor),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor().withColor(summaryColor),
        startAction = startAction,
        endActions = endActions,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = navigation?.onClick ?: onClick,
        role = role,
        enabled = enabled,
        selected = selected,
        startBadge = startBadge,
        endBadgeCount = endBadgeCount,
        endIcon = endIcon,
    )
}

/**
 * 应用统一列表行，承载自定义内容。
 *
 * 与标题 / 摘要重载共用行容器、点击反馈与内边距，内容由调用方组合；封装层仍不绘制额外视觉。
 * 自定义内容按单行参与起始图标对齐，行内需要多行排版时由起始内容自行居中。
 *
 * @param modifier 修饰符
 * @param startAction 行首内容，通常为图标
 * @param endActions 行尾内容槽
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认 [AppBasicComponentDefaults.InsideMargin]
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 整行点击回调，为空时整行不可点击
 * @param role 无障碍语义角色
 * @param enabled 整行是否可交互，默认可用
 * @param content 行主体内容
 * @author Joker.X
 */
@Composable
fun AppBasicComponent(
    modifier: Modifier = Modifier,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    enabled: Boolean = true,
    containerTransform: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val navigation = containerNavigationOrNull(containerTransform, onClick)
    BasicComponent(
        modifier = modifier.then(navigation?.modifier ?: Modifier),
        startAction = startAction,
        endActions = endActions,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = navigation?.onClick ?: onClick,
        role = role,
        enabled = enabled,
        content = content,
    )
}

/**
 * 列表行默认值。
 *
 * @author Joker.X
 */
object AppBasicComponentDefaults {

    /**
     * 行内边距：水平 [SpacePaddingLarge]（16dp）、垂直 10dp。
     *
     * 与 COUI BasicComponent 的默认内边距一致，替换封装后列表行高保持不变。
     */
    val InsideMargin = PaddingValues(
        horizontal = SpacePaddingLarge,
        vertical = 10.dp,
    )
}

/**
 * 用显式颜色覆盖列表行标题或摘要配色。
 *
 * @param color 显式颜色，为空时保持 COUI 默认配色
 * @return 应用后的 COUI 配色
 * @author Joker.X
 */
@Composable
internal fun BasicComponentColors.withColor(color: Color?): BasicComponentColors = color?.let {
    // 禁用态沿用 COUI 默认禁用色，只替换启用态颜色。
    BasicComponentColors(
        color = it,
        disabledColor = disabledColor,
    )
} ?: this

/**
 * 列表行浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppBasicComponentPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = "自动化规则",
                    summary = "最近一次执行耗时 120ms",
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_share),
                            contentDescription = null,
                            size = SizeIconPage,
                        )
                    },
                    endActions = {
                        AppText(text = "12", level = AppTextLevel.CAPTION)
                    },
                    onClick = {},
                )
                AppBasicComponent(title = "仅标题行")
                AppBasicComponent(
                    title = "禁用行",
                    summary = "当前不可用",
                    enabled = false,
                    onClick = {},
                )
            }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_share),
                            contentDescription = null,
                            size = SizeIconPage,
                        )
                    },
                    endActions = {
                        AppText(text = "详情", level = AppTextLevel.CAPTION)
                    },
                    onClick = {},
                ) {
                    AppText(text = "自定义内容行", level = AppTextLevel.SUBTITLE)
                    AppText(text = "内容由调用方组合", level = AppTextLevel.CAPTION)
                }
            }
        }
    }
}
