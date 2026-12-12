package com.joker.defthand.core.ui.component.segment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.SegmentButton

/**
 * 应用分段控件。
 *
 * 直接承载 COUI [SegmentButton]：胶囊轨道高度 40dp、指示器内缩 4dp、标签左右内边距 12dp、
 * 最小段宽 52dp、轨道与指示器配色、位置 / 宽度 / 高度弹簧、按压缩放、拖动指示器切换、
 * 鼠标悬停与键盘焦点全部沿用 COUI 默认值，封装层不叠加底色、描边、圆角或额外内边距。
 *
 * 宽度规则：传入固定宽度（例如 [Modifier.fillMaxWidth]）时由 COUI 按标签内容分配段宽；
 * 小屏按 4 列、中屏 6 列、大屏 8 列响应式网格上限收窄并居中。标签超过可用宽度时单行末尾省略，
 * 不再横向滚动。
 *
 * @param items 分段文案，顺序即展示顺序
 * @param selectedIndex 当前选中的分段下标，越界时收敛到有效范围
 * @param onSelectedIndexChange 选中分段变化回调
 * @param modifier 修饰符
 * @param enabled 是否响应触摸与键盘操作
 * @author Joker.X
 */
@Composable
fun AppSegmentButton(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // 空列表没有可选分段，直接跳过组合，避免 COUI 布局读取不存在的子项。
    if (items.isEmpty()) return
    SegmentButton(
        items = items,
        selectedIndex = selectedIndex.coerceIn(0, items.lastIndex),
        onSelectedIndexChange = onSelectedIndexChange,
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * 分段控件浅色 + 深色预览。
 *
 * 覆盖两段、三段、禁用以及五段长文案：五段在固定宽度下由 COUI 分配段宽，超出部分单行省略。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSegmentButtonPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppSegmentButton(
                items = listOf("本地模型", "供应商配置"),
                selectedIndex = 0,
                onSelectedIndexChange = {},
                modifier = Modifier.fillMaxWidth(),
            )
            AppSegmentButton(
                items = listOf("无线调试", "电脑 ADB", "Root"),
                selectedIndex = 1,
                onSelectedIndexChange = {},
                modifier = Modifier.fillMaxWidth(),
            )
            AppSegmentButton(
                items = listOf("录制", "订阅"),
                selectedIndex = 0,
                onSelectedIndexChange = {},
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
            )
            // 五段长文案：固定宽度下均分段宽，标签单行省略。
            AppSegmentButton(
                items = listOf("当前设备能力", "全部能力", "系统应用", "用户应用", "未安装应用"),
                selectedIndex = 2,
                onSelectedIndexChange = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
