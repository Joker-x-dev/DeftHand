package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import kotlinx.coroutines.delay
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.demo.api.R.string as Label

/** 基础行按信息密度、图标、徽标与状态分组对照。 */
internal fun LazyListScope.basicRows() {
    item(key = "text-title") { SectionHeading(Label.list_guide_content, topSpacing = 0.dp) }
    item(key = "text") {
        AppCard {
            AppListGroup {
                item(key = "title") {
                    AppBasicComponent(title = stringResource(Label.list_guide_short_title))
                }
                item(key = "summary") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_header),
                        summary = stringResource(Label.list_guide_sub),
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
                        endActions = { RowValue(stringResource(Label.list_guide_builtin)) },
                    )
                }
            }
        }
    }
    item(key = "icons-title") { SectionHeading(Label.list_guide_details) }
    item(key = "icons") {
        AppCard {
            AppListGroup {
                item(key = "time") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_time),
                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_clock) },
                        endActions = { RowValue("14:30") },
                    )
                }
                item(key = "usage") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_usage),
                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_file) },
                        summary = "128 MB / 1 GB",
                        endActions = { RowValue("12.5%") },
                    )
                }
                item(key = "permission") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_leading),
                        summary = stringResource(Label.list_guide_sub),
                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_shield) },
                        endActions = { AppTag(text = stringResource(Label.guide_readonly)) },
                    )
                }
            }
        }
    }
    item(key = "badges-title") { SectionHeading(Label.list_guide_counts) }
    item(key = "badges") {
        AppCard {
            AppListGroup {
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
        }
    }
    item(key = "status-title") { SectionHeading(Label.list_guide_statuses) }
    item(key = "status") {
        AppCard {
            AppListGroup {
                item(key = "online") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_positive),
                        summary = "https://example.org",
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
                    var active by rememberSaveable { mutableStateOf(false) }
                    var switching by rememberSaveable { mutableStateOf(false) }
                    // 示例模拟异步切换，不调用业务服务。
                    LaunchedEffect(switching) {
                        if (switching) {
                            delay(800)
                            active = !active
                            switching = false
                        }
                    }
                    AppStatusSwitchingPreference(
                        title = stringResource(Label.list_guide_switching),
                        summary = stringResource(Label.list_guide_switch_hint),
                        status = stringResource(if (active) Label.list_guide_on else Label.list_guide_inactive),
                        switching = switching,
                        onClick = { switching = true },
                    )
                }
                item(key = "disabled") {
                    AppBasicComponent(
                        title = stringResource(Label.list_guide_disabled_row),
                        summary = stringResource(Label.guide_unavailable),
                        enabled = false,
                    )
                }
            }
        }
    }
}

/**
 * 非交互的简短行尾值。
 * @param value 展示文本
 */
@Composable
private fun RowValue(value: String) {
    AppText(text = value, level = AppTextLevel.CAPTION, color = AppColors.onSurfaceSecondary)
}
