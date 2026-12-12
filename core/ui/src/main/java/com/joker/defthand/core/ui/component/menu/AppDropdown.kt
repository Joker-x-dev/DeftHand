package com.joker.defthand.core.ui.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem

/**
 * 下拉菜单条目。
 *
 * 字段与 COUI [DropdownItem] 一一对应，图标与尾部提示槽以组合函数形式传入，由封装层转交给 COUI 绘制。
 *
 * @param text 条目标题
 * @param onClick 点击回调，为空时点击无业务响应
 * @param enabled 是否可点击，禁用时置灰并忽略点击
 * @param selected 是否处于选中态，选中项尾部显示对勾
 * @param alert 是否为警示项，标题使用错误色
 * @param summary 条目摘要，为空时不展示
 * @param icon 标题前的图标，回调参数为 COUI 预设尺寸的修饰符
 * @param hint 标题与选中指示之间的提示槽，最大宽度 40dp
 * @author Joker.X
 */
@Immutable
data class AppDropdownItem(
    val text: String,
    val onClick: (() -> Unit)? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val alert: Boolean = false,
    val summary: String? = null,
    val icon: (@Composable (Modifier) -> Unit)? = null,
    val hint: (@Composable () -> Unit)? = null,
)

/**
 * 下拉菜单分组。
 *
 * 多个分组在弹出层内以 COUI 分组分隔线隔开，分组可声明不可点击的标题。
 *
 * @param items 分组内的条目
 * @param enabled 整组是否启用，为 false 时组内条目全部置灰
 * @param title 分组标题，为空时不展示
 * @param horizontal 是否为 COUI 横向条目行，仅弹出层模式生效
 * @author Joker.X
 */
@Immutable
data class AppDropdownGroup(
    val items: List<AppDropdownItem>,
    val enabled: Boolean = true,
    val title: String? = null,
    val horizontal: Boolean = false,
)

/**
 * 把项目侧分组转换为 COUI 下拉分组。
 *
 * @return COUI 下拉分组
 * @author Joker.X
 */
internal fun AppDropdownGroup.toCouiEntry(): DropdownEntry = DropdownEntry(
    items = items.map { it.toCouiItem() },
    enabled = enabled,
    title = title,
    horizontal = horizontal,
)

/**
 * 把项目侧条目转换为 COUI 下拉条目。
 *
 * @return COUI 下拉条目
 * @author Joker.X
 */
internal fun AppDropdownItem.toCouiItem(): DropdownItem = DropdownItem(
    text = text,
    enabled = enabled,
    selected = selected,
    onClick = onClick,
    icon = icon,
    summary = summary,
    hint = hint,
    alert = alert,
)
