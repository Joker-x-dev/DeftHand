package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.model.MindDraft
import com.joker.defthand.feature.ai.impl.runtime.chat.MindSettings

/**
 * 感知与通知组合表单，仅渲染草稿与授权提示。
 * @param draft 打开或重试时的草稿
 * @param onConfirm 提交通过校验的草稿
 */
internal fun showMindSettingsSheet(draft: MindDraft, onConfirm: (MindDraft) -> Unit) {
    val sources = listOf(Capability.LISTENER, Capability.CALENDAR_READ)
    val grants = CapabilityState.snapshot(sources + Capability.NOTIFY)
    showAppFormBottomSheet<MindDraft, Unit, Int>(
        title = AppBottomSheetState.resolveString(R.string.studio_settings),
        initial = draft,
        scrollFeedback = true,
        validator = {
            if (MindSettings.packages(it.packages) == null) mapOf(Unit to R.string.mind_invalid)
            else emptyMap()
        },
        errorIndex = { 1 },
        onConfirm = onConfirm,
    ) { value, errors, edit ->
        val settings = value.settings
        item {
            val first = stringResource(R.string.mind_enable_first)
            AppFormGroup {
                item {
                    AppSwitchPreference(
                        title = stringResource(R.string.mind_background),
                        summary = stringResource(R.string.mind_background_info),
                        checked = settings.enabled,
                        onCheckedChange = { edit(value.copy(settings = settings.copy(enabled = it))) },
                    )
                }
                item {
                    AppSwitchPreference(
                        title = stringResource(R.string.studio_include),
                        summary = stringResource(R.string.studio_memory_hint),
                        checked = value.memory,
                        onCheckedChange = { edit(value.copy(memory = it)) },
                    )
                }
                item {
                    AppSwitchPreference(
                        title = stringResource(R.string.mind_sources),
                        summary = when {
                            !settings.enabled -> first
                            settings.sources && !grants.isReady(sources) -> stringResource(R.string.mind_pending_permission)
                            else -> stringResource(R.string.mind_sources_info)
                        },
                        checked = settings.enabled && settings.sources,
                        enabled = settings.enabled,
                        onCheckedChange = { edit(value.copy(settings = settings.copy(sources = it))) },
                    )
                }
                item {
                    AppSwitchPreference(
                        title = stringResource(R.string.mind_important),
                        summary = when {
                            !settings.enabled -> first
                            settings.notify && !grants[Capability.NOTIFY] -> stringResource(R.string.mind_pending_permission)
                            else -> stringResource(R.string.mind_important_info)
                        },
                        checked = settings.enabled && settings.notify,
                        enabled = settings.enabled,
                        onCheckedChange = { edit(value.copy(settings = settings.copy(notify = it))) },
                    )
                }
            }
        }
        item {
            AppColumn {
                AppPreferenceCategory(stringResource(R.string.mind_exclude))
                AppInputView(
                    value = value.packages,
                    onValueChange = { edit(value.copy(packages = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.mind_hint),
                    singleLine = false,
                    maxLines = 8,
                    errorMessage = errors[Unit]?.let { stringResource(it) }.orEmpty(),
                )
            }
        }
    }
}
