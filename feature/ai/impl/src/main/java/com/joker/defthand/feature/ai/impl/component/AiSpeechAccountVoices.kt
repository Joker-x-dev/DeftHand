package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.datastore.AiAccountVoice
import com.joker.defthand.feature.ai.api.datastore.AiAccountVoiceCategory
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure

/**
 * 账号可用音色面板。
 *
 * 展示按当前草稿连接拉取的账号音色，支持关键词搜索、按来源分类筛选、刷新与失败重试；
 * 点击音色行把真实音色 ID 写回当前播报服务商草稿。加载中保留已有列表，失败时展示脱敏后的错误说明。
 *
 * @param voices 已拉取的音色列表
 * @param loading 是否正在拉取
 * @param failure 最近一次拉取失败
 * @param selectedVoiceId 当前草稿音色 ID
 * @param onRefresh 刷新或重试回调
 * @param onSelect 选择音色回调
 * @param onDismiss 关闭面板回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechAccountVoicesPanel(
    voices: List<AiAccountVoice>,
    loading: Boolean,
    failure: AiSpeechFailure?,
    selectedVoiceId: String,
    onRefresh: () -> Unit,
    onSelect: (AiAccountVoice) -> Unit,
    onDismiss: () -> Unit,
) {
    // 搜索关键词只作用于当前面板，旋转后保留。
    var query by rememberSaveable { mutableStateOf("") }
    // 选中的分类，null 表示全部。
    var selectedCategory by rememberSaveable { mutableStateOf<AiAccountVoiceCategory?>(null) }
    val categories = voices.map { it.category }.distinct()
    val activeCategory = selectedCategory?.takeIf { it in categories }
    val needle = query.trim().lowercase()
    val filtered = voices.filter { voice ->
        (activeCategory == null || voice.category == activeCategory) &&
            (needle.isEmpty() || voice.name.lowercase().contains(needle) ||
                voice.id.lowercase().contains(needle) || voice.description.lowercase().contains(needle))
    }
    AppCard {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            padding = SpacePaddingSmall,
        ) {
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppText(
                    text = stringResource(AiImplRes.string.ai_speech_account_voices_title),
                    level = AppTextLevel.SUBTITLE,
                    color = AppColors.onSurface,
                )
            }
            AiSpeechInputField(
                value = query,
                onValueChange = { query = it },
                labelRes = AiImplRes.string.ai_speech_account_voices_search_hint,
            )
            if (categories.isNotEmpty()) {
                AppChipGroup(
                    singleSelection = true,
                    selectionRequired = true,
                    selectedIndices = setOf(if (activeCategory == null) 0 else categories.indexOf(activeCategory) + 1),
                    onSelectionChange = { indices ->
                        val index = indices.firstOrNull() ?: 0
                        selectedCategory = if (index == 0) null else categories.getOrNull(index - 1)
                    },
                ) {
                    AppChip(
                        selected = isSelected(0),
                        onClick = { toggle(0) },
                        label = stringResource(AiImplRes.string.ai_speech_account_voice_cat_all),
                    )
                    categories.forEachIndexed { index, category ->
                        AppChip(
                            selected = isSelected(index + 1),
                            onClick = { toggle(index + 1) },
                            label = stringResource(category.labelRes()),
                        )
                    }
                }
            }
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_speech_account_voices_refresh),
                    onClick = onRefresh,
                    enabled = !loading,
                )
                if (loading) {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_speech_account_voices_loading),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceSecondary,
                    )
                }
                if (failure != null && !loading) {
                    AppText(
                        text = failure.message(),
                        level = AppTextLevel.LABEL,
                        color = AppColors.error,
                    )
                    AppTextButton(
                        text = stringResource(AiImplRes.string.ai_speech_account_voices_retry),
                        onClick = onRefresh,
                    )
                }
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_speech_action_close),
                    onClick = onDismiss,
                )
            }
            when {
                loading && voices.isEmpty() -> Unit
                failure != null && voices.isEmpty() -> AiSpeechNote(
                    stringResource(AiImplRes.string.ai_speech_account_voices_failed),
                )
                voices.isEmpty() -> AiSpeechNote(stringResource(AiImplRes.string.ai_speech_account_voices_empty))
                filtered.isEmpty() -> AiSpeechNote(stringResource(AiImplRes.string.ai_speech_account_voices_no_match))
                else -> {
                    AppListGroup {
                        filtered.take(MAX_VISIBLE_VOICES).forEach { voice ->
                            item(key = voice.id) {
                                AppBasicComponent(
                                    title = voice.name,
                                    summary = listOf(voice.id, voice.description, voice.language)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    titleColor = if (voice.id == selectedVoiceId) AppColors.primary else null,
                                    endActions = if (voice.id == selectedVoiceId) {
                                        {
                                            AppText(
                                                text = stringResource(AiImplRes.string.ai_speech_account_voice_selected),
                                                level = AppTextLevel.LABEL,
                                                color = AppColors.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = { onSelect(voice) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 账号音色分类名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
private fun AiAccountVoiceCategory.labelRes(): Int = when (this) {
    AiAccountVoiceCategory.CLONED -> AiImplRes.string.ai_speech_account_voice_cat_cloned
    AiAccountVoiceCategory.DESIGNED -> AiImplRes.string.ai_speech_account_voice_cat_designed
    AiAccountVoiceCategory.SYSTEM -> AiImplRes.string.ai_speech_account_voice_cat_system
    AiAccountVoiceCategory.OTHER -> AiImplRes.string.ai_speech_account_voice_cat_other
}

/** 面板单次展示的音色数量上限。 */
private const val MAX_VISIBLE_VOICES = 80

/** 唯一性说明：面板渲染需要的内边距令牌。 */
private val SpacePaddingSmall = com.joker.defthand.core.designsystem.theme.SpacePaddingSmall

/**
 * 账号音色列表态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechAccountVoicesPanelPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechAccountVoicesPanel(
                    voices = PreviewAccountVoices,
                    loading = false,
                    failure = null,
                    selectedVoiceId = "voice_clone_01",
                    onRefresh = {},
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }
    }
}

/**
 * 账号音色失败态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechAccountVoicesPanelFailurePreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechAccountVoicesPanel(
                    voices = emptyList(),
                    loading = false,
                    failure = AiSpeechFailure(
                        code = com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode.SERVER,
                        ttsProvider = com.joker.defthand.feature.ai.api.datastore.AiTtsProvider.MINIMAX,
                    ),
                    selectedVoiceId = "",
                    onRefresh = {},
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }
    }
}

/** 账号音色预览数据。 */
private val PreviewAccountVoices = listOf(
    AiAccountVoice(
        id = "voice_clone_01",
        name = "我的播客音色",
        category = AiAccountVoiceCategory.CLONED,
        description = "沉稳 · 自然",
        language = "zh-CN",
    ),
    AiAccountVoice(
        id = "voice_design_02",
        name = "温柔旁白",
        category = AiAccountVoiceCategory.DESIGNED,
        description = "温柔知性",
        language = "zh-CN",
    ),
    AiAccountVoice(
        id = "female-chengshu",
        name = "成熟女声",
        category = AiAccountVoiceCategory.SYSTEM,
        description = "女声 · 沉稳知性",
    ),
)
