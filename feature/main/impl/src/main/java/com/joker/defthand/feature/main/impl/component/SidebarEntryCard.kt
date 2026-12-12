package com.joker.defthand.feature.main.impl.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 侧边抽屉内偏好条目的内边距。
 *
 * 抽屉属于窄栏场景，纵向留白取最小档，避免两行条目叠加后超过组件行高基线；
 * 横向保持与卡片文字起点对齐，使模式条目、功能入口与会话记录使用同一套内边距。
 *
 * @author Joker.X
 */
val SidebarPreferenceMargin = PaddingValues(
    horizontal = SpaceHorizontalLarge,
    vertical = SpaceVerticalXSmall,
)

/**
 * 侧边抽屉的入口条目。
 *
 * 只承载渲染所需的数据，跳转由条目自身的回调完成。
 *
 * @param iconResId 图标资源 ID
 * @param titleResId 条目文案资源 ID
 * @param onClick 点击回调
 * @author Joker.X
 */
class SidebarEntry(
    @param:DrawableRes val iconResId: Int,
    @param:StringRes val titleResId: Int,
    val onClick: () -> Unit,
)

/**
 * 侧边抽屉的入口卡片。
 *
 * 规则与录制模式的抽屉条目只有图标与文案，点击后进入对应二级页面。
 *
 * @param entries 卡片内的入口条目，按声明顺序自上而下排列
 * @author Joker.X
 */
@Composable
fun SidebarEntryCard(entries: List<SidebarEntry>) {
    AppCard {
        // 入口条目同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
        AppListGroup {
            entries.forEach { entry ->
                item(key = entry.titleResId) {
                    AppArrowPreference(
                        title = stringResource(entry.titleResId),
                        startAction = {
                            CommonIcon(
                                resId = entry.iconResId,
                                contentDescription = null,
                                size = SizeIconEntry,
                            )
                        },
                        // 抽屉属于窄栏场景，行内边距保持抽屉统一的紧凑取值。
                        insideMargin = SidebarPreferenceMargin,
                        onClick = entry.onClick,
                    )
                }
            }
        }
    }
}
/**
 * 抽屉入口卡片浅色 + 深色预览。
 *
 * 取值与录制模式的抽屉条目同构，覆盖入口条目的图标、文案与箭头三段布局。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SidebarEntryCardPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(
                    horizontal = SpaceHorizontalLarge,
                    vertical = SpaceVerticalLarge,
                ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
        ) {
            SidebarEntryCard(
                entries = listOf(
                    SidebarEntry(
                        iconResId = MainRes.drawable.ic_tabler_building_store,
                        titleResId = MainRes.string.workspace_sidebar_record_market,
                        onClick = {},
                    ),
                    SidebarEntry(
                        iconResId = MainRes.drawable.ic_tabler_upload,
                        titleResId = MainRes.string.workspace_sidebar_my_publish,
                        onClick = {},
                    ),
                    SidebarEntry(
                        iconResId = CoreRes.drawable.ic_tabler_heart,
                        titleResId = MainRes.string.workspace_sidebar_favorite,
                        onClick = {},
                    ),
                ),
            )
        }
    }
}