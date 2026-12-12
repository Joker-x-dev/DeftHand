package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiMimoAsrLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音识别设置分区。
 *
 * 分区由开关与下拉组成的服务商卡片、服务商专属输入卡片和识别偏好卡片依次构成，区块标题由页面提供：
 * 服务商专属字段只在当前服务商下出现，避免同时展示无关配置；服务商固定使用的协议模型作为
 * 下拉摘要展示，不再单独占用说明行。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechRecognitionSection(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onClearCredential: (AiSpeechCredentialField) -> Unit,
) {
    val providers = AiAsrProvider.entries
    val providerLabels = asrProviderItems()
    val languages = AiSpeechLanguage.entries
    val languageLabels = languages.map { language -> stringResource(language.labelRes()) }
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppCard {
            AppListGroup {
                item {
                    AppSwitchPreference(
                        title = stringResource(AiImplRes.string.ai_speech_recognition_enabled),
                        startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_microphone) },
                        checked = settings.recognitionEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(recognitionEnabled = enabled) }
                        },
                    )
                }
                item {
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_asr_provider,
                        iconRes = AiImplRes.drawable.ic_tabler_server,
                        items = providerLabels,
                        selectedIndex = providers.indexOf(settings.asrProvider),
                        enabled = settings.recognitionEnabled,
                        summary = asrModelSummary(settings.asrProvider),
                        onSelectedIndexChange = { index ->
                            providers.getOrNull(index)?.let { provider ->
                                onUpdateSettings { it.copy(asrProvider = provider) }
                            }
                        },
                    )
                }
            }
        }
        AiSpeechRecognitionProviderFields(
            settings = settings,
            credentials = credentials,
            onUpdateSettings = onUpdateSettings,
            onUpdateCredential = onUpdateCredential,
            onClearCredential = onClearCredential,
        )
        AppCard {
            AppListGroup {
                item {
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_recognition_language,
                        iconRes = AiImplRes.drawable.ic_tabler_language,
                        items = languageLabels,
                        selectedIndex = languages.indexOf(settings.recognitionLanguage),
                        enabled = settings.recognitionEnabled,
                        onSelectedIndexChange = { index ->
                            languages.getOrNull(index)?.let { language ->
                                onUpdateSettings { it.copy(recognitionLanguage = language) }
                            }
                        },
                    )
                }
                item {
                    AppSwitchPreference(
                        title = stringResource(AiImplRes.string.ai_speech_auto_send),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_arrow_right) },
                        checked = settings.autoSendOnPause,
                        enabled = settings.recognitionEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoSendOnPause = enabled) }
                        },
                    )
                }
                item {
                    AiSpeechSilencePreference(
                        settings = settings,
                        enabled = settings.recognitionEnabled && settings.autoSendOnPause,
                        onUpdateSettings = onUpdateSettings,
                    )
                }
                item {
                    AppSwitchPreference(
                        title = stringResource(AiImplRes.string.ai_speech_refine),
                        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                        summary = stringResource(AiImplRes.string.ai_speech_refine_summary),
                        checked = settings.refineTranscript,
                        enabled = settings.recognitionEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(refineTranscript = enabled) }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 识别服务商专属字段。
 *
 * 下拉属于设置行，收在页面卡片内；地址、密钥与旧版鉴权字段使用自带底色的输入卡片，
 * 两类容器不相互嵌套。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechRecognitionProviderFields(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onClearCredential: (AiSpeechCredentialField) -> Unit,
) {
    when (settings.asrProvider) {
        AiAsrProvider.SYSTEM -> Unit
        AiAsrProvider.QWEN_REALTIME,
        AiAsrProvider.QWEN_FLASH,
        -> {
            AppCard {
                AiSpeechRegionPreference(
                    region = settings.qwen.region,
                    onRegionChange = { region -> onUpdateSettings { it.copy(qwen = it.qwen.copy(region = region)) } },
                )
            }
            AiSpeechBaseUrlField(
                value = settings.qwen.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(qwen = it.qwen.copy(baseUrl = url)) } },
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.QWEN_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
                onClear = onClearCredential,
            )
        }
        AiAsrProvider.DOUBAO -> {
            AiSpeechBaseUrlField(
                value = settings.doubao.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(doubao = it.doubao.copy(baseUrl = url)) } },
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.DOUBAO_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
                onClear = onClearCredential,
            )
            AiSpeechDoubaoAuthFields(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
            )
        }
        AiAsrProvider.MIMO -> {
            AppCard {
                val languages = AiMimoAsrLanguage.entries
                AiSpeechDropdown(
                    titleRes = AiImplRes.string.ai_speech_mimo_language,
                    iconRes = AiImplRes.drawable.ic_tabler_language,
                    items = languages.map { language -> stringResource(language.labelRes()) },
                    selectedIndex = languages.indexOf(settings.mimo.language),
                    onSelectedIndexChange = { index ->
                        languages.getOrNull(index)?.let { language ->
                            onUpdateSettings { it.copy(mimo = it.mimo.copy(language = language)) }
                        }
                    },
                )
            }
            AiSpeechBaseUrlField(
                value = settings.mimo.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(mimo = it.mimo.copy(baseUrl = url)) } },
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.MIMO_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
                onClear = onClearCredential,
            )
        }
        AiAsrProvider.DEEPSEEK -> {
            AiSpeechBaseUrlField(
                value = settings.deepseek.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(deepseek = it.deepseek.copy(baseUrl = url)) } },
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.DEEPSEEK_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
                onClear = onClearCredential,
            )
        }
    }
}

/**
 * 识别服务商固定使用的协议模型。
 *
 * @param provider 当前识别服务商
 * @return 模型说明；系统识别没有固定云端模型时返回 null
 * @author Joker.X
 */
@Composable
private fun asrModelSummary(provider: AiAsrProvider): String? = when (provider) {
    AiAsrProvider.SYSTEM -> null
    AiAsrProvider.QWEN_REALTIME -> stringResource(AiImplRes.string.ai_speech_asr_model_qwen_realtime)
    AiAsrProvider.QWEN_FLASH -> stringResource(AiImplRes.string.ai_speech_asr_model_qwen_flash)
    AiAsrProvider.DOUBAO -> stringResource(AiImplRes.string.ai_speech_asr_model_doubao)
    AiAsrProvider.MIMO -> stringResource(AiImplRes.string.ai_speech_asr_model_mimo)
    AiAsrProvider.DEEPSEEK -> stringResource(AiImplRes.string.ai_speech_asr_model_deepseek)
}

/**
 * 地域选择。
 *
 * @param region 当前地域
 * @param onRegionChange 地域变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechRegionPreference(region: AiSpeechRegion, onRegionChange: (AiSpeechRegion) -> Unit) {
    val regions = AiSpeechRegion.entries
    AiSpeechDropdown(
        titleRes = AiImplRes.string.ai_speech_region,
        iconRes = AiImplRes.drawable.ic_tabler_world,
        items = regions.map { item -> stringResource(item.labelRes()) },
        selectedIndex = regions.indexOf(region),
        onSelectedIndexChange = { index ->
            regions.getOrNull(index)?.let(onRegionChange)
        },
    )
}

/**
 * 豆包旧版鉴权字段。
 *
 * 开关作为设置行收在页面卡片内，AppId 输入使用自带底色的输入卡片。
 *
 * @param settings 语音设置
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechDoubaoAuthFields(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    AppCard {
        AppSwitchPreference(
            title = stringResource(AiImplRes.string.ai_speech_legacy_auth),
            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_key) },
            summary = stringResource(AiImplRes.string.ai_speech_legacy_auth_summary),
            checked = settings.doubao.legacyAuth,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(doubao = it.doubao.copy(legacyAuth = enabled)) } },
        )
    }
    // 旧版鉴权开启后才需要 AppId，统一展开分组承担出现与收起动画。
    AppExpandableGroupContent(expanded = settings.doubao.legacyAuth) {
        AiSpeechInputField(
            value = settings.doubao.appId,
            onValueChange = { value -> onUpdateSettings { it.copy(doubao = it.doubao.copy(appId = value)) } },
            labelRes = AiImplRes.string.ai_speech_app_id,
        )
    }
}

/**
 * 停顿时长选择。
 *
 * 已有自定义值也出现在选项中，避免切换服务商后下拉显示错位。
 *
 * @param settings 语音设置
 * @param enabled 是否可操作
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechSilencePreference(
    settings: AiSpeechSettings,
    enabled: Boolean,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val options = (AiSpeechSettings.AUTO_SEND_SILENCE_OPTIONS + settings.autoSendSilenceMs).distinct().sorted()
    AiSpeechDropdown(
        titleRes = AiImplRes.string.ai_speech_auto_send_delay,
        iconRes = AiImplRes.drawable.ic_tabler_clock,
        items = options.map { millis ->
            stringResource(AiImplRes.string.ai_speech_silence_format, millis / 1000f)
        },
        selectedIndex = options.indexOf(settings.autoSendSilenceMs),
        enabled = enabled,
        onSelectedIndexChange = { index ->
            options.getOrNull(index)?.let { millis ->
                onUpdateSettings { it.copy(autoSendSilenceMs = millis) }
            }
        },
    )
}

/**
 * 语音识别设置区浅色/深色预览。
 *
 * 展示开启识别并选用千问实时识别时的字段组合。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechRecognitionSectionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_recognition,
                    topSpacing = 0.dp,
                )
            }
            item {
                AiSpeechRecognitionSection(
                    settings = PreviewSpeechSettings,
                    credentials = PreviewSpeechCredentials,
                    onUpdateSettings = {},
                    onUpdateCredential = { _, _ -> },
                    onClearCredential = {},
                )
            }
        }
    }
}

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"

/** 识别设置预览数据。 */
private val PreviewSpeechSettings = AiSpeechSettings(
    recognitionEnabled = true,
    asrProvider = AiAsrProvider.QWEN_REALTIME,
)

/** 识别凭据预览数据。 */
private val PreviewSpeechCredentials = AiSpeechCredentials(qwenAsr = PreviewSpeechSecret)
