package com.joker.defthand.core.ui.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import io.github.suqi8.coui.kmp.basic.SwipeAction
import io.github.suqi8.coui.kmp.basic.SwipeActionItem
import io.github.suqi8.coui.kmp.basic.SwipeActionItemState
import io.github.suqi8.coui.kmp.basic.SwipeActionItemState as CouiSwipeActionItemState

/**
 * 滑动操作项的一个操作按钮。
 *
 * 与 COUI `SwipeAction` 同构，页面无需直接依赖 COUI 类型即可声明「置顶 / 标记 / 删除」这类滑动操作。
 *
 * @param label 操作文字，为空时只显示图标
 * @param icon 操作图标
 * @param color 操作底色，`Color.Unspecified` 时使用 COUI 默认底色
 * @param contentDescription 无障碍描述，默认与 [label] 相同
 * @author Joker.X
 */
data class AppSwipeAction(
    val label: String? = null,
    val icon: ImageVector? = null,
    val color: Color = Color.Unspecified,
    val contentDescription: String? = label,
)

/**
 * 列表行的滑动操作菜单。
 *
 * 直接承载 COUI `SwipeActionItem`：向起始侧滑动露出操作区，滑过菜单或 [fastDeleteEnabled] 时松手即删除。
 * 封装层只把 [AppSwipeAction] 转成 COUI 类型，不改底色、圆角、手势阈值与动画。
 *
 * 行内容通常是 `AppCard` 内的一行，操作按钮不超过 3 个；超过时改用行尾菜单。
 *
 * @param actions 操作按钮，按滑动菜单中从内容侧到行尾的顺序展示；内置删除固定在最右端
 * @param onActionClick 操作点击回调，参数为 [actions] 中的下标
 * @param content 行内容
 * @param modifier 修饰符
 * @param enabled 是否允许滑动，默认可用
 * @param onDelete 内置删除回调，为空时不展示内置删除项
 * @param fastDeleteEnabled 是否开启滑过菜单即删除，默认关闭
 * @param deleteContentDescription 内置删除项的无障碍描述
 * @author Joker.X
 */
@Composable
fun AppSwipeActionItem(
    actions: List<AppSwipeAction>,
    onActionClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
    fastDeleteEnabled: Boolean = false,
    deleteContentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val state: SwipeActionItemState = rememberSwipeActionItemStateFor()
    SwipeActionItem(
        actions = actions.map { action ->
            SwipeAction(
                label = action.label,
                icon = action.icon,
                color = action.color,
                contentDescription = action.contentDescription,
            )
        },
        onActionClick = onActionClick,
        modifier = modifier,
        state = state,
        enabled = enabled,
        onDelete = onDelete,
        fastDeleteEnabled = fastDeleteEnabled,
        deleteContentDescription = deleteContentDescription,
        content = content,
    )
}

/**
 * 创建滑动操作项状态。
 *
 * @return COUI 滑动状态，允许调用方在删除后收起菜单
 * @author Joker.X
 */
@Composable
private fun rememberSwipeActionItemStateFor(): CouiSwipeActionItemState {
    return remember { CouiSwipeActionItemState() }
}

/**
 * 滑动操作项浅色 + 深色预览。
 *
 * 使用两枚文字操作 + 内置删除，核对滑动露出位置与删除底色。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSwipeActionItemPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppSwipeActionItem(
                actions = listOf(
                    AppSwipeAction(label = "置顶", color = Color(0xFF1677FF)),
                    AppSwipeAction(label = "标记", color = Color(0xFFFF8A00)),
                ),
                onActionClick = {},
                onDelete = {},
                deleteContentDescription = "删除",
            ) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(title = "团队午餐", summary = "向起始侧滑动以显示操作")
                }
            }
        }
    }
}
