package com.joker.defthand.core.ui.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.CardListGroupScope

/**
 * 卡片内列表分组的行构建器。
 *
 * 每调用一次 [item] 就向分组追加一行，行位置由 COUI 按实际行数解析为首行、中间行、末行或单行，
 * 行内容自行读取该位置决定圆角与内边距。
 *
 * @author Joker.X
 */
interface AppListGroupScope {

    /**
     * 追加一行。
     *
     * @param key 稳定 key，用于在前面的行增删时保留本行状态
     * @param showDivider 是否在满足 COUI 绘制条件时于本行下方绘制分隔线
     * @param content 行内容，通常为设置项或 [BasicComponent]
     */
    fun item(key: Any? = null, showDivider: Boolean = true, content: @Composable () -> Unit)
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
    Column(modifier = modifier) {
        CardListGroup(showDividers = showDividers) {
            // COUI 的行构建器只在组合期收集行声明，适配器把项目侧行声明原样转交。
            AppListGroupScopeImpl(this).apply(content)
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
 * 把项目侧行声明转交给 COUI 分组作用域。
 *
 * @param delegate COUI 分组作用域
 * @author Joker.X
 */
private class AppListGroupScopeImpl(
    private val delegate: CardListGroupScope,
) : AppListGroupScope {

    /**
     * 追加一行到 COUI 分组。
     *
     * @param key 稳定 key
     * @param showDivider 是否绘制本行下方的分隔线
     * @param content 行内容
     */
    override fun item(key: Any?, showDivider: Boolean, content: @Composable () -> Unit) {
        delegate.item(key = key, showDivider = showDivider, content = content)
    }
}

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
