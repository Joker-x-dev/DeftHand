package com.joker.defthand.core.ui.component.form

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppHorizontalDivider
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.AppListGroupScope
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory

/**
 * 同卡片内的表单设置项，分隔线由 COUI 处理。
 * @param modifier 行组语义及布局修饰符
 * @param content 设置项声明
 */
@Composable
fun AppFormGroup(modifier: Modifier = Modifier, content: AppListGroupScope.() -> Unit) {
    AppCard { AppListGroup(modifier = modifier, content = content) }
}

/**
 * 声明条件行，保留行标识以完成收起动画。
 * @param key 稳定行标识
 * @param expanded 展开状态
 * @param content 条件字段
 */
fun AppListGroupScope.animatedFormItem(key: Any, expanded: Boolean, content: @Composable () -> Unit) {
    animatedListItem(key, expanded, content)
}

/**
 * 输入设置项不绘制组内分隔线。下一行在前一项无错误时补线。
 * @param key 当前行标识
 * @param previousHasError 上一个输入框是否正在显示错误
 * @param content 当前行内容
 */
fun AppListGroupScope.itemAfterInput(key: Any, previousHasError: Boolean, content: @Composable () -> Unit) {
    item(key = key) {
        if (!previousHasError) AppHorizontalDivider(Modifier.padding(horizontal = SpaceHorizontalLarge))
        content()
    }
}

/**
 * 并排字段使用统一间距，错误提示不改变相邻字段的顶部位置。
 * @param content 横向字段，通过 weight 指定相对宽度
 */
@Composable
fun AppFormRow(content: @Composable RowScope.() -> Unit) {
    AppRow(
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/**
 * 带标题操作的表单分组，标题与内容之间沿用 COUI 内边距。
 * @param title 分组标题
 * @param action 操作文案
 * @param onAction 操作事件，为空时隐藏按钮
 * @param endWidget 标题右侧内容槽，用于说明入口
 * @param content 正文
 */
@Composable
fun AppFormSection(
    title: String,
    action: String,
    onAction: (() -> Unit)?,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AppColumn {
        AppPreferenceCategory(
            title = title,
            endWidget = if (endWidget != null || onAction != null) {
                {
                    endWidget?.invoke(this)
                    if (onAction != null) AppCategoryTextButton(action, onClick = onAction)
                }
            } else {
                null
            },
        )
        content()
    }
}

/**
 * 标题与设置卡片同属一个列表项，沿用分组标题间距并补齐分组底部留白。
 * @param title 分组标题
 * @param endWidget 标题右侧内容槽
 * @param content 卡片内设置项
 */
@Composable
fun AppFormCardSection(
    title: String,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
    content: AppListGroupScope.() -> Unit,
) {
    AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
        AppPreferenceCategory(title = title, endWidget = endWidget)
        AppFormGroup(content = content)
    }
}

/**
 * 可增减的短字段组。按稳定键保留未删除项的焦点及内部状态。
 * @param rows 按显示顺序排列的字段
 * @param rowKey 业务稳定标识
 * @param field 行号及对应字段
 */
@Composable
fun <T> AppFormRepeatGroup(rows: Iterable<T>, rowKey: (T) -> Any, field: @Composable (Int, T) -> Unit) {
    AppColumn(
        modifier = Modifier.animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        rows.forEachIndexed { index, row -> key(rowKey(row)) { field(index, row) } }
    }
}

/**
 * 将长动态组的每行作为独立列表项，允许首错定位到具体行。
 * @param rows 按显示顺序排列的字段
 * @param rowKey 列表内唯一且可保存的稳定键
 * @param field 行号和字段，首行可同时承载分组标题
 */
fun <T> LazyListScope.formRepeatItems(
    rows: List<T>,
    rowKey: (T) -> Any,
    field: @Composable (Int, T) -> Unit,
) {
    itemsIndexed(rows, key = { _, row -> rowKey(row) }) { index, row ->
        AppColumn(modifier = Modifier.animateItem()) { field(index, row) }
    }
}
