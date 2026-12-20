package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.demo.api.R.string as Label

/** 展示整行跳转与行尾独立操作，表单控件由跳转目标集中演示。 */
internal fun LazyListScope.interactiveRows() {
    item(key = "routes-title") { SectionHeading(Label.list_guide_navigation) }
    item(key = "routes") {
        AppCard {
            AppArrowPreference(
                title = stringResource(Label.list_guide_editor),
                summary = stringResource(Label.guide_form_summary),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_pencil) },
                onClick = DemoNavigator::toFormGuide,
            )
        }
    }
    item(key = "split-title") { SectionHeading(Label.guide_split) }
    item(key = "split") { SeparateActions() }
}

/** 相同的左侧跳转分别搭配独立开关、文本按钮与图标按钮。 */
@Composable
private fun SeparateActions() {
    var enabled by rememberSaveable { mutableStateOf(true) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var favorite by rememberSaveable { mutableStateOf(false) }
    AppCard {
        AppListGroup {
            item(key = "switch") {
                AppSwitchWithDividerPreference(
                    title = stringResource(Label.list_guide_trailing_switch),
                    summary = stringResource(Label.guide_split_hint),
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    onClick = DemoNavigator::toFormGuide,
                )
            }
            item(key = "text") {
                AppButtonPreference(
                    title = stringResource(Label.list_guide_trailing_text),
                    summary = stringResource(Label.list_guide_pin_hint),
                    onClick = DemoNavigator::toFormGuide,
                    buttonText = stringResource(if (pinned) Label.list_guide_unpin else Label.list_guide_pin),
                    onButtonClick = { pinned = !pinned },
                )
            }
            item(key = "icon") {
                AppActionWithDividerPreference(
                    title = stringResource(Label.list_guide_trailing_icon),
                    summary = stringResource(if (favorite) Label.list_guide_added else Label.list_guide_normal),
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
    }
}
