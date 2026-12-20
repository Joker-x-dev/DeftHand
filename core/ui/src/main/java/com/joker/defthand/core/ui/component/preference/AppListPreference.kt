package com.joker.defthand.core.ui.component.preference

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.suqi8.coui.kmp.preference.ListPreference
import io.github.suqi8.coui.kmp.preference.ListPreferenceEntry
import io.github.suqi8.coui.kmp.preference.MultiSelectListPreference
import io.github.suqi8.coui.kmp.preference.SlideSelectPreference

/**
 * 单选列表设置项，点击选项即回填。需要页面提供弹层宿主。
 * @param title 行标题
 * @param items 可选文本
 * @param selectedIndex 已选下标
 * @param cancelText 取消文案
 * @param enabled 是否可用
 * @param onSelectedIndexChange 单选结果
 */
@Composable
fun AppListPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    cancelText: String,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    ListPreference(
        title = title,
        entries = remember(items) { items.map { ListPreferenceEntry(it) } },
        selectedIndex = selectedIndex,
        cancelButtonText = cancelText,
        enabled = enabled,
        onSelectedIndexChange = onSelectedIndexChange,
    )
}

/**
 * 多选列表设置项，由 COUI 在对话框内暂存选择并在确认时回填。
 * @param title 行标题
 * @param items 可选文本
 * @param selectedIndices 已选下标
 * @param confirmText 确认文案
 * @param cancelText 取消文案
 * @param enabled 是否可用
 * @param onSelectedIndicesChange 确认后的多选结果
 */
@Composable
fun AppMultiSelectListPreference(
    title: String,
    items: List<String>,
    selectedIndices: Set<Int>,
    confirmText: String,
    cancelText: String,
    enabled: Boolean = true,
    onSelectedIndicesChange: (Set<Int>) -> Unit,
) {
    MultiSelectListPreference(
        title = title,
        entries = remember(items) { items.map { ListPreferenceEntry(it) } },
        selectedIndices = selectedIndices,
        confirmButtonText = confirmText,
        cancelButtonText = cancelText,
        enabled = enabled,
        onSelectedIndicesChange = onSelectedIndicesChange,
    )
}

/**
 * 行尾显示当前值和上下指示符，选择方式由调用方决定。
 * @param title 行标题
 * @param selectionText 当前值
 * @param summary 操作提示
 * @param enabled 是否可用
 * @param onClick 点击回调
 */
@Composable
fun AppSlideSelectPreference(
    title: String,
    selectionText: String,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    SlideSelectPreference(
        title = title,
        selectionText = selectionText,
        summary = summary,
        enabled = enabled,
        onClick = onClick,
    )
}
