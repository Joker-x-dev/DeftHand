package com.joker.defthand.feature.voicecontrol.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.icon.AppIconSize
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.voicecontrol.impl.R
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlTargetApp

/** 目标应用列表最大可见高度，超出后列表内部滚动。 */
private val TargetAppListMaxHeight = 380.dp

/**
 * 小窗目标应用选择对话框。
 *
 * 支持按应用名或包名搜索，展示应用图标、名称与包名；选中后交由调用方写入偏好并关闭。
 * 列表为空、无搜索结果分别展示独立提示，不以同名应用的第一个结果代替用户选择。
 *
 * @param show 是否显示
 * @param apps 可选目标应用列表
 * @param selectedPackage 当前选中的包名，为空表示未选择
 * @param onDismiss 关闭回调
 * @param onPick 选中应用回调，参数为包名
 * @author Joker.X
 */
@Composable
internal fun VoiceControlTargetAppPickerDialog(
    show: Boolean,
    apps: List<VoiceControlTargetApp>,
    selectedPackage: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    // 搜索关键词，对话框关闭后再次打开恢复为空。
    var query by remember(show) { mutableStateOf("") }
    // 按应用名或包名过滤后的候选列表。
    val filteredApps = remember(apps, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            apps
        } else {
            apps.filter { app ->
                app.name.contains(keyword, ignoreCase = true) ||
                    app.packageName.contains(keyword, ignoreCase = true)
            }
        }
    }
    AppDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.voicecontrol_target_picker_title),
        customContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppTextField(
                    value = query,
                    onValueChange = { value -> query = value },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.voicecontrol_target_picker_hint),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(SpaceVerticalSmall))
                if (filteredApps.isEmpty()) {
                    AppText(
                        text = stringResource(
                            if (apps.isEmpty()) {
                                R.string.voicecontrol_target_picker_no_apps
                            } else {
                                R.string.voicecontrol_target_picker_empty
                            },
                        ),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = TargetAppListMaxHeight),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                    ) {
                        items(items = filteredApps, key = { app -> app.packageName }) { app ->
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                AppListGroup(showDividers = false) {
                                    item(key = app.packageName) {
                                        AppBasicComponent(
                                            title = app.name,
                                            summary = app.packageName,
                                            startAction = {
                                                AppIcon(
                                                    name = app.name,
                                                    icon = rememberAppIconByPackage(app.packageName),
                                                    size = AppIconSize.SMALL,
                                                )
                                            },
                                            endActions = {
                                                if (app.packageName == selectedPackage) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                                                    ) {
                                                        AppText(
                                                            text = stringResource(R.string.voicecontrol_target_picker_selected),
                                                            level = AppTextLevel.LABEL,
                                                            color = AppColors.primary,
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = { onPick(app.packageName) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * 目标应用选择对话框浅色 + 深色预览。
 */
@ComponentPreviewLightAndDark
@Composable
private fun VoiceControlTargetAppPickerDialogPreview() {
    AppTheme {
        AppScaffold(
            showBackIcon = false,
            useLargeTopBar = false,
            contentShouldConsumePadding = true,
        ) { _ ->
            VoiceControlTargetAppPickerDialog(
                show = true,
                apps = listOf(
                    VoiceControlTargetApp("com.android.notes", "便签"),
                    VoiceControlTargetApp("com.tencent.mm", "微信"),
                    VoiceControlTargetApp("tv.danmaku.bili", "哔哩哔哩"),
                ),
                selectedPackage = "com.android.notes",
                onDismiss = {},
                onPick = {},
            )
        }
    }
}
