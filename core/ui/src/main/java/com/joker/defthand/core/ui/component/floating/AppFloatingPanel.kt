package com.joker.defthand.core.ui.component.floating

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 悬浮面板标题栏与可滚动内容，收起操作独立于正文滚动。
 * @param title 面板标题
 * @param icon 模式图标资源
 * @param collapseLabel 收起按钮的无障碍描述
 * @param onCollapse 收起事件
 * @param modifier 面板修饰符
 * @param accent 模式强调色
 * @param onClose 结束窗口会话，为空时仅提供最小化
 * @param headerModifier 系统窗口的标题拖动区域
 * @param contentKey 正文结构标识，切换时执行过渡，连续输入和计时保持稳定
 * @param content 业务内容与操作区
 */
@Composable
fun AppFloatingPanel(
    title: String,
    icon: Int,
    collapseLabel: String,
    onCollapse: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Color = AppColors.primary,
    onClose: (() -> Unit)? = null,
    contentKey: Any? = null,
    headerModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 首次显示交由窗口展开动画；正文切换保留同一份输入框、焦点与点击回调。
    val transition = remember { Animatable(1f) }
    val previousKey = remember { mutableStateOf(contentKey) }
    LaunchedEffect(contentKey) {
        if (previousKey.value != contentKey) {
            previousKey.value = contentKey
            transition.snapTo(0f)
            transition.animateTo(1f, tween(220))
        }
    }
    Column(modifier.fillMaxWidth().padding(SpacePaddingLarge), Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppFloatingHeader(title, icon, collapseLabel, onCollapse, modifier = headerModifier, accent = accent, onClose = onClose)
        Column(
            modifier = Modifier.graphicsLayer {
                val progress = transition.value
                alpha = 0.55f + 0.45f * progress
                scaleX = 0.975f + 0.025f * progress
                scaleY = scaleX
                translationY = SpaceVerticalMedium.toPx() * (1f - progress)
            }.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            content = content,
        )
    }
}

/**
 * 悬浮窗标题栏和操作条共用的实色图标按钮。
 * @param icon 图标资源
 * @param label 无障碍说明
 * @param tint 操作强调色
 * @param onClick 点击事件
 */
@Composable
fun AppFloatingAction(
    icon: Int,
    label: String,
    tint: Color = AppColors.onSurface,
    onClick: () -> Unit,
) {
    AppIconButton(
        painter = painterResource(icon),
        contentDescription = label,
        onClick = onClick,
        modifier = Modifier.size(SizeIconButton),
        iconSize = SizeIconAction,
        tint = tint,
        material = false,
    )
}

/**
 * 窗口标题与独立操作区。系统窗口通过修饰符传入宿主的拖动手势。
 * @param title 标题
 * @param icon 场景图标
 * @param collapseLabel 收起操作说明
 * @param onCollapse 最小化回调
 * @param modifier 标题栏布局及拖动手势
 * @param accent 图标强调色
 * @param onClose 关闭窗口
 */
@Composable
fun AppFloatingHeader(
    title: String,
    icon: Int,
    collapseLabel: String,
    onCollapse: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Color = AppColors.primary,
    onClose: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        CommonIcon(icon, tint = accent, size = SizeIconEntry)
        AppText(
            text = title,
            modifier = Modifier.weight(1f),
            level = AppTextLevel.BODY,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row {
            if (onCollapse != null) AppFloatingAction(R.drawable.ui_floating_minimize, collapseLabel, onClick = onCollapse)
            if (onClose != null) {
                AppFloatingAction(
                    CoreRes.drawable.ic_tabler_x,
                    stringResource(R.string.ui_floating_close),
                    onClick = onClose,
                )
            }
        }
    }
}
