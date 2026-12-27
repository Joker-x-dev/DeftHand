package com.joker.defthand.feature.demo.impl.view

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroupScope
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.demo.api.R.string as Label

/** 展示整行跳转与行尾独立操作，表单控件由跳转目标集中演示。 */
internal fun LazyListScope.interactiveRows() {
    guideListSection("routes", Label.list_guide_navigation) {
        item(key = "navigation") {
            AppArrowPreference(
                title = stringResource(Label.list_guide_navigation),
                summary = stringResource(Label.list_guide_navigation_summary),
                containerTransform = true,
                onClick = DemoNavigator::toFormGuide,
            )
        }
    }
    guideListSection("split", Label.guide_split) { SeparateActions() }
    guideListSection("row-action", Label.list_guide_row_action_section) { RowActionCard() }
}

/** 整行触发操作，行尾短值提示进度，完成后不再响应点击。 */
private fun AppListGroupScope.RowActionCard() {
    item(key = "row-action") {
        var done by rememberSaveable { mutableStateOf(false) }
        val action = stringResource(if (done) Label.list_guide_done else Label.list_guide_process)
        AppBasicComponent(
            modifier = Modifier.animateContentSize(),
            title = stringResource(Label.list_guide_row_action),
            summary = stringResource(
                if (done) Label.list_guide_row_action_done_summary else Label.list_guide_row_action_summary,
            ),
            endActions = {
                AnimatedContent(targetState = action, label = "row-action") { text ->
                    AppText(
                        text = text,
                        level = AppTextLevel.CAPTION,
                        color = if (done) AppColors.onSurfaceSecondary else AppColors.primary,
                    )
                }
            },
            role = if (done) null else Role.Button,
            onClick = if (done) null else ({ done = true }),
        )
    }
}

/** 相同的左侧跳转分别搭配独立开关、文本按钮与图标按钮。 */
private fun AppListGroupScope.SeparateActions() {
    item(key = "switch") {
        var enabled by rememberSaveable { mutableStateOf(true) }
        AppSwitchWithDividerPreference(
            title = stringResource(Label.list_guide_trailing_switch),
            summary = stringResource(Label.guide_split_hint),
            checked = enabled,
            onCheckedChange = { enabled = it },
            containerTransform = true,
            onClick = DemoNavigator::toFormGuide,
        )
    }
    item(key = "text") {
        var pinned by rememberSaveable { mutableStateOf(false) }
        // 行尾按钮文案保持稳定，状态写入摘要，避免按钮点击目标随文字变化。
        AppButtonPreference(
            title = stringResource(Label.list_guide_trailing_text),
            summary = stringResource(if (pinned) Label.list_guide_pinned else Label.list_guide_pin_hint),
            containerTransform = true,
            onClick = DemoNavigator::toFormGuide,
            buttonText = stringResource(Label.list_guide_pin),
            onButtonClick = { pinned = !pinned },
        )
    }
    item(key = "icon") {
        var favorite by rememberSaveable { mutableStateOf(false) }
        AppActionWithDividerPreference(
            title = stringResource(Label.list_guide_trailing_icon),
            summary = stringResource(if (favorite) Label.list_guide_added else Label.list_guide_normal),
            containerTransform = true,
            onClick = DemoNavigator::toFormGuide,
            trailing = {
                AppIconButton(
                    painter = painterResource(CoreRes.drawable.ic_tabler_heart),
                    contentDescription = stringResource(if (favorite) Label.list_guide_unfavorite else Label.list_guide_favorite),
                    material = false,
                    tint = if (favorite) AppColors.primary else AppColors.onSurfaceSecondary,
                    onClick = { favorite = !favorite },
                )
            },
        )
    }
}
