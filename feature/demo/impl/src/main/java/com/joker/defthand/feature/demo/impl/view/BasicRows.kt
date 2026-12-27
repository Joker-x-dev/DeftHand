package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.demo.api.R.string as Label
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator

/**
 * 基础行按信息密度、图标、徽标与状态分组对照。
 * @param active 当前开关值
 * @param switching 切换是否进行中
 * @param onSwitch 开始切换
 */
internal fun LazyListScope.basicRows(active: Boolean, switching: Boolean, onSwitch: () -> Unit) {
    guideListSection("text", Label.list_guide_content) {
        item(key = "title") {
            AppBasicComponent(title = stringResource(Label.list_guide_short_title))
        }
        item(key = "summary") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_header),
                summary = stringResource(Label.list_guide_sub),
            )
        }
        item(key = "tag") {
            AppBasicComponent(
                content = {
                    AppRow(
                        fillMaxWidth = false,
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                    ) {
                        AppText(
                            text = stringResource(Label.list_guide_tag_title),
                            style = AppTextStyles.headline1,
                            color = AppColors.onSurface,
                        )
                        AppTag(
                            text = stringResource(Label.list_guide_tag_new),
                            tone = AppTagTone.PRIMARY,
                        )
                    }
                    AppText(
                        text = stringResource(Label.list_guide_tag_summary),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceSecondary,
                    )
                },
            )
        }
        item(key = "long") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_long_title),
                summary = stringResource(Label.list_guide_long_summary),
            )
        }
        item(key = "value") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_origin),
                endActions = { GuideTrailingValue(stringResource(Label.list_guide_builtin)) },
            )
        }
    }
    guideListSection("icons", Label.list_guide_details) {
        item(key = "time") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_time),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_clock) },
                endActions = { GuideTrailingValue("14:30") },
            )
        }
        item(key = "usage") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_usage),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_file) },
                summary = "128 MB / 1 GB",
                endActions = { GuideTrailingValue("12.5%") },
            )
        }
        item(key = "leading") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_leading),
                summary = stringResource(Label.list_guide_sub),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_info_circle) },
                endActions = { AppTag(text = stringResource(Label.guide_readonly)) },
            )
        }
    }
    guideListSection("badges", Label.list_guide_counts) {
        item(key = "leading") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_alerts),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_bell) },
                startBadge = true,
            )
        }
        item(key = "point") {
            AppBasicComponent(title = stringResource(Label.list_guide_updates), endBadgeCount = 0)
        }
        item(key = "count") {
            AppBasicComponent(title = stringResource(Label.list_guide_inbox), endBadgeCount = 12)
        }
    }
    guideListSection("status", Label.list_guide_statuses) {
        item(key = "online") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_positive),
                summary = stringResource(Label.list_guide_state_summary),
                endActions = { AppTag(text = stringResource(Label.list_guide_ready), tone = AppTagTone.SUCCESS) },
            )
        }
        item(key = "warning") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_negative),
                summary = stringResource(Label.list_guide_expired),
                endActions = { AppTag(text = stringResource(Label.list_guide_retry), tone = AppTagTone.WARNING) },
            )
        }
        item(key = "switching") {
            AppStatusSwitchingPreference(
                title = stringResource(Label.list_guide_switching),
                summary = stringResource(Label.list_guide_switch_hint),
                status = stringResource(if (active) Label.list_guide_on else Label.list_guide_inactive),
                switching = switching,
                onClick = if (switching) null else onSwitch,
            )
        }
        item(key = "disabled") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_disabled_row),
                summary = stringResource(Label.guide_unavailable),
                endActions = {
                    GuideTrailingValue(
                        value = stringResource(Label.list_guide_unavailable),
                        color = AppColors.disabledOnSurface,
                    )
                },
                enabled = false,
            )
        }
    }
    guideListSection(
        key = "info",
        titleResId = Label.list_guide_info_section,
        endWidget = {
            AppInfoTooltip(
                text = stringResource(Label.list_guide_info_section_tooltip),
                compact = true,
            )
        },
    ) {
        item(key = "row") {
            AppBasicComponent(
                title = stringResource(Label.list_guide_info_row),
                endActions = {
                    AppInfoTooltip(
                        text = stringResource(Label.list_guide_info_row_tooltip),
                        showArrow = false,
                    )
                },
            )
        }
        item(key = "navigation") {
            AppArrowPreference(
                title = stringResource(Label.list_guide_info_navigation),
                endActions = {
                    AppInfoTooltip(
                        text = stringResource(Label.list_guide_info_navigation_tooltip),
                        showArrow = false,
                    )
                },
                containerTransform = true,
                onClick = DemoNavigator::toFormGuide,
            )
        }
        item(key = "switch") {
            var checked by rememberSaveable { mutableStateOf(false) }
            AppSwitchPreference(
                title = stringResource(Label.list_guide_info_switch),
                checked = checked,
                onCheckedChange = { checked = it },
                endActions = {
                    AppInfoTooltip(
                        text = stringResource(Label.list_guide_info_switch_tooltip),
                        showArrow = false,
                    )
                },
            )
        }
    }
}
