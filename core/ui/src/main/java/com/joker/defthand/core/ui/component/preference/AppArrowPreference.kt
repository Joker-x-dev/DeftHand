package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.containerNavigationOrNull
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import com.joker.defthand.core.ui.component.list.withColor
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.BasicComponentDefaults
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用统一跳转设置项。
 *
 * 行容器、点击反馈与右侧箭头全部由 COUI [ArrowPreference] 绘制：箭头固定为 12 × 24dp 的右向
 * chevron，启用态取主题三级标签色、禁用态取四级标签色，封装层不替换图标也不叠加底色。
 * 标题与摘要字号沿用 COUI 的 headlineXS 与 bodyS（令牌 headline1 / footnote1），与
 * [com.joker.defthand.core.ui.component.list.AppBasicComponent] 的列表行一致。
 *
 * @param title 设置项标题
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param summary 设置项摘要，为空时不展示
 * @param enabled 是否可点击，默认可用
 * @param titleColor 标题颜色覆盖，为空时使用 [BasicComponentDefaults.titleColor]
 * @param summaryColor 摘要颜色覆盖，为空时使用 [BasicComponentDefaults.summaryColor]
 * @param startAction 行首内容，通常为图标
 * @param endActions 箭头之前的行尾内容槽
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认与列表行同源
 * @param holdDownState 是否处于按下状态，用于弹出层展开期间保持按压反馈
 * @author Joker.X
 */
@Composable
fun AppArrowPreference(
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    titleColor: Color? = null,
    summaryColor: Color? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable RowScope.() -> Unit = {},
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    containerTransform: Boolean = false,
) {
    val navigation = containerNavigationOrNull(containerTransform, onClick)
    ArrowPreference(
        title = title,
        modifier = modifier.then(navigation?.modifier ?: Modifier),
        titleColor = BasicComponentDefaults.titleColor().withColor(titleColor),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor().withColor(summaryColor),
        startAction = startAction,
        endActions = endActions,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = navigation?.onClick ?: onClick,
        holdDownState = holdDownState,
        enabled = enabled,
    )
}

/**
 * 跳转设置项浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppArrowPreferencePreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppArrowPreference(title = "无线网络", onClick = {})
                AppArrowPreference(
                    title = "存储空间",
                    summary = "管理应用缓存与数据库文件",
                    endActions = {
                        AppText(
                            text = "1.2 GB",
                            level = AppTextLevel.CAPTION,
                            modifier = Modifier.padding(end = SpaceHorizontalSmall),
                        )
                    },
                    onClick = {},
                )
                AppArrowPreference(
                    title = "个人信息",
                    summary = "查看和修改个人资料",
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_share),
                            contentDescription = null,
                            size = SizeIconPage,
                        )
                    },
                    onClick = {},
                )
                AppArrowPreference(
                    title = "禁用项",
                    summary = "当前不可用",
                    titleColor = AppColors.onSurfaceContainerVariant,
                    enabled = false,
                )
            }
        }
    }
}
