package com.joker.defthand.core.ui.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.LocalCardListPosition

/**
 * 卡片内列表分组的行构建器。
 *
 * 每调用一次 [item] 就向分组追加一行，行位置按当前可见行解析为首行、中间行、末行或单行，
 * 隐藏的条件行不参与位置和分隔线计算，行内容自行读取该位置决定圆角与内边距。
 *
 * @author Joker.X
 */
interface AppListGroupScope {

    /**
     * 追加一行。
     *
     * @param key 稳定 key，用于在前面的行增删时保留本行状态
     * @param showDivider 是否在满足 COUI 绘制条件时于本行下方绘制分隔线
     * @param visible 本行当前是否参与可见布局
     * @param content 行内容，通常为设置项或 [BasicComponent]
     */
    fun item(key: Any? = null, showDivider: Boolean = true, visible: Boolean = true, content: @Composable () -> Unit)
}

/**
 * 条件行的声明常驻，展开和收起由 COUI 同步处理高度及透明度。
 * @param key 行的稳定标识
 * @param expanded 是否显示
 * @param content 行内容
 */
fun AppListGroupScope.animatedListItem(key: Any, expanded: Boolean, content: @Composable () -> Unit) {
    item(key = key, showDivider = expanded, visible = expanded) {
        AppExpandableGroupContent(expanded = expanded) { content() }
    }
}

/**
 * 页面或弹层的动态条目，由 Lazy 布局处理进出及相邻项位移。
 * @param key 与位置无关的可保存条目标识
 * @param content 条目内容
 */
fun LazyListScope.animatedPageItem(key: Any, content: @Composable () -> Unit) {
    item(key = key) {
        Column(modifier = Modifier.animateItem()) { content() }
    }
}

/**
 * 卡片内列表分组。
 *
 * 直接承载 COUI [CardListGroup]：行位置、行间分隔线、按压时分隔线淡出以及行悬停层全部由
 * COUI 绘制，封装层不叠加卡片底色、圆角、阴影或额外内边距。调用方负责在 [AppCard] 等内容
 * 容器内使用，行间不要再手工插入分隔线。
 *
 * @param modifier 修饰符，仅作用于承载分组的布局容器
 * @param showDividers 是否绘制行间分隔线，默认 [AppListGroupDefaults.ShowDividers]
 * @param content 行声明，使用 [AppListGroupScope.item] 追加各行
 * @author Joker.X
 */
@Composable
fun AppListGroup(
    modifier: Modifier = Modifier,
    showDividers: Boolean = AppListGroupDefaults.ShowDividers,
    content: AppListGroupScope.() -> Unit,
) {
    // 先收集行声明，再按可见行计算卡片首尾位置，避免隐藏的条件行留下底部分隔线。
    val rows = AppListGroupRows().apply(content).rows
    val visibleRows = rows.indices.filter { index -> rows[index].visible }
    Column(modifier = modifier) {
        CardListGroup(showDividers = showDividers) {
            rows.forEachIndexed { index, row ->
                val position = when {
                    !row.visible -> CardListPosition.None
                    visibleRows.size == 1 -> CardListPosition.Full
                    visibleRows.first() == index -> CardListPosition.Head
                    visibleRows.last() == index -> CardListPosition.Tail
                    else -> CardListPosition.Middle
                }
                item(
                    key = row.key,
                    showDivider = row.showDivider && row.visible,
                ) {
                    CompositionLocalProvider(LocalCardListPosition provides position) {
                        row.content()
                    }
                }
            }
        }
    }
}

/**
 * 列表分组默认值。
 *
 * @author Joker.X
 */
object AppListGroupDefaults {

    /** 默认绘制行间分隔线，与 COUI [CardListGroup] 的默认值一致。 */
    const val ShowDividers: Boolean = true
}

/**
 * 收集项目侧行声明，供分组按可见行重算位置。
 * @author Joker.X
 */
private class AppListGroupRows : AppListGroupScope {

    /** 按声明顺序保存的行。 */
    val rows = mutableListOf<AppListGroupRow>()

    /**
     * 追加一行到分组声明。
     *
     * @param key 稳定 key
     * @param showDivider 是否绘制本行下方的分隔线
     * @param visible 本行当前是否参与可见布局
     * @param content 行内容
     */
    override fun item(key: Any?, showDivider: Boolean, visible: Boolean, content: @Composable () -> Unit) {
        rows += AppListGroupRow(key, showDivider, visible, content)
    }
}

/**
 * 一行列表声明。
 * @property key 稳定标识
 * @property showDivider 是否允许绘制分隔线
 * @property visible 是否参与可见布局
 * @property content 行内容
 */
private data class AppListGroupRow(
    val key: Any?,
    val showDivider: Boolean,
    val visible: Boolean,
    val content: @Composable () -> Unit,
)

/**
 * 卡片内列表分组浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppListGroupPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item { AppBasicComponent(title = "无线网络", summary = "已连接", onClick = {}) }
                    item { AppBasicComponent(title = "蓝牙", onClick = {}) }
                    item { AppBasicComponent(title = "移动网络", onClick = {}) }
                }
            }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 关闭分隔线时行位置仍按首行 / 末行解析，圆角与内边距保持一致。
                AppListGroup(showDividers = false) {
                    item { AppBasicComponent(title = "单行分组", onClick = {}) }
                }
            }
        }
    }
}
