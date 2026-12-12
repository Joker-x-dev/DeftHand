package com.joker.defthand.core.ui.component.chip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import io.github.suqi8.coui.kmp.basic.Chip
import io.github.suqi8.coui.kmp.basic.ChipDefaults

/**
 * 可选标签。
 *
 * 用于关键词、筛选项、推荐词等短文本的可选或可点按入口。选中底色与文字色交叉淡入、
 * 按压缩放与按压 / 悬停蒙层、键盘焦点描边、关闭图标展开动画全部由 COUI [Chip] 绘制：
 * 默认 32dp 高胶囊、12dp 左右内边距、14sp 标签、52dp 最小宽度与 300dp 最大宽度沿用
 * [io.github.suqi8.coui.kmp.basic.ChipDefaults]，封装层不改变配色、圆角、内边距与最小尺寸，
 * 也不叠加底色、描边或额外裁剪。
 *
 * 多标签排列与选中集合管理由 [AppChipGroup] 承载；需要非选中语义的推荐词入口时使用
 * [AppChipGroup] 且不传选中集合。
 *
 * @param selected 是否处于选中态
 * @param onClick 点按回调，选中动画与按压反馈由 COUI 处理
 * @param label 标签文本，单行，超出可用宽度时末尾省略
 * @param modifier 修饰符
 * @param count 标签后的附加计数文本，例如已启用数量；颜色与标签文字保持一致（选中/未选中各自跟随）
 * @param icon 前置图标，绘制在 COUI 预留的 16dp 图标槽位内
 * @param onClose 关闭回调，非空时标签尾部展开关闭图标
 * @param enabled 是否响应触摸与键盘操作
 * @author Joker.X
 */
@Composable
fun AppChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    count: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Chip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        // 计数与标签同色：countColor 置为 Unspecified 时 COUI 回退到当前状态的标签文字色。
        colors = ChipDefaults.chipColors().copy(countColor = Color.Unspecified),
        onClose = onClose,
        count = count,
    )
}

/**
 * 可选标签浅色 + 深色预览。
 *
 * 覆盖未选中 / 选中、计数、关闭图标、前置图标与禁用态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppChipPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppChip(selected = false, onClick = {}, label = "未选中")
                AppChip(selected = true, onClick = {}, label = "已选中")
                AppChip(selected = true, onClick = {}, label = "全部", count = "12/20")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppChip(
                    selected = false,
                    onClick = {},
                    label = "可关闭",
                    onClose = {},
                )
                AppChip(
                    selected = false,
                    onClick = {},
                    label = "带图标",
                    icon = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            size = SizeIconCompact,
                        )
                    },
                )
                AppChip(selected = false, onClick = {}, label = "禁用", enabled = false)
            }
        }
    }
}
