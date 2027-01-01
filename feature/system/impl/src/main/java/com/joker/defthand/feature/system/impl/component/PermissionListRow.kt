package com.joker.defthand.feature.system.impl.component

import androidx.compose.ui.platform.LocalDensity
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 权限状态、系统跳转与原地操作共用的列表行。
 * @param title 权限或操作名称
 * @param value 行尾状态或动作
 * @param summary 补充说明
 * @param iconRes 行首图标
 * @param showArrow 可点击行是否显示箭头，权限中心开启，原地操作默认关闭
 * @param enabled 操作是否可用
 * @param containerTransform 仅应用内跳转使用容器展开
 * @param onClick 整行点击事件，空值表示只读
 */
@Composable
internal fun PermissionListRow(
    title: String,
    value: String,
    summary: String? = null,
    @DrawableRes iconRes: Int? = null,
    showArrow: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    containerTransform: Boolean = false,
) {
    val icon: (@Composable () -> Unit)? = iconRes?.let { id ->
        {
            // 自定义图标槽不继承行的禁用透明度。
            Box(modifier = if (enabled) Modifier else Modifier.alpha(AppColors.disabledOnSurface.alpha)) {
                AppPreferenceIcon(id)
            }
        }
    }
    val description = summary?.takeUnless { it.isBlank() || it == value }
    // 大字体下使用完整行宽，避免英文状态在狭窄尾栏逐字换行。
    val stacked = LocalDensity.current.fontScale >= 1.3f || value.length > 10
    val detail = if (stacked) listOfNotNull(value.takeIf { it.isNotBlank() }, description).joinToString("\n") else description
    val trailing: @Composable () -> Unit = {
        AnimatedContent(targetState = value, label = "permission-value") { text ->
            AppText(
                text = text,
                level = AppTextLevel.CAPTION,
                color = when {
                    !enabled -> AppColors.disabledOnSurface
                    onClick != null && !showArrow -> AppColors.primary
                    else -> AppColors.onSurfaceSecondary
                },
            )
        }
    }
    // 保持同一布局节点，授权后摘要和箭头收起时平滑改变行高。
    Box(modifier = Modifier.animateContentSize()) {
        if (enabled && showArrow && onClick != null) {
            AppArrowPreference(
                title = title,
                summary = detail,
                startAction = icon,
                endActions = { if (!stacked) trailing() },
                containerTransform = containerTransform,
                onClick = onClick,
            )
        } else {
            val action = onClick.takeIf { enabled }
            AppBasicComponent(
                title = title,
                summary = detail,
                startAction = icon,
                endActions = { if (!stacked) trailing() },
                enabled = enabled,
                role = if (action == null) null else Role.Button,
                onClick = action,
            )
        }
    }
}
