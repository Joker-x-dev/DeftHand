package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音表单控件共享的只读渲染参数。
 * @property enabled 是否允许编辑
 * @property errors 当前方向的字段提示
 */
internal data class SpeechFormFields(
    val enabled: Boolean = true,
    val errors: Map<SpeechField, AiSpeechFailure> = emptyMap(),
)

/**
 * 区分格式错误和必填缺失，不回显地址和凭据内容。
 * @param field 对应输入项
 * @return 本地化的字段错误，校验通过时为空
 */
@Composable
private fun SpeechFormFields.errorText(field: SpeechField?): String {
    val error = field?.let(errors::get) ?: return ""
    return when {
        error.detail == "invalid_base_url" -> stringResource(AiImplRes.string.ai_speech_invalid_url)
        error.detail == "oss_invalid" && field == SpeechField.Bucket -> stringResource(AiImplRes.string.ai_speech_invalid_bucket)
        error.detail == "oss_invalid" && field == SpeechField.Prefix -> stringResource(AiImplRes.string.ai_speech_invalid_prefix)
        else -> error.message()
    }
}

/** 服务商专用控件在当前表单范围内读取保存锁与校验结果。 */
internal val LocalSpeechForm = compositionLocalOf { SpeechFormFields() }

/**
 * 单行或多行文本字段。
 *
 * 输入区自带卡片底色，字段名放在卡片内部，占位提示为空值时的填写说明。
 *
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @param labelRes 字段名资源
 * @param keyboardType 键盘类型
 * @param enabled 是否可编辑
 * @param singleLine 是否单行；false 时为固定高度的多行形态
 * @param modifier 修饰符
 * @param label 占位提示，为空时不显示
 * @param maxCount 最大字符数，0 表示不限制
 * @param field 对应校验字段
 * @param required 当前条件下是否必填
 * @param showCount 是否显示字数统计，仅在 [maxCount] 大于 0 时生效
 * @author Joker.X
 */
@Composable
internal fun AiSpeechInputField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes labelRes: Int,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier,
    label: String = "",
    maxCount: Int = 0,
    showCount: Boolean = false,
    field: SpeechField? = null,
    required: Boolean = false,
) {
    AppInputView(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        title = stringResource(labelRes),
        required = required,
        errorMessage = LocalSpeechForm.current.errorText(field),
        label = label,
        enabled = enabled && LocalSpeechForm.current.enabled,
        showCount = showCount,
        maxCount = maxCount,
        showClearButton = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = singleLine,
    )
}

/**
 * 密钥字段。
 *
 * 与服务地址等字段复用同一套卡片式输入外观；已保存的密钥默认以密码圆点展示，
 * 通过内置尾部图标切换明文，空值即表示未配置，不再额外提供重复的清除操作。
 *
 * @param field 凭据字段
 * @param credentials 语音凭据
 * @param required 是否必须填写独立密钥
 * @param onValueChange 凭据变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSecretField(
    field: AiSpeechCredentialField,
    credentials: AiSpeechCredentials,
    onValueChange: (AiSpeechCredentialField, String) -> Unit,
    required: Boolean = true,
) {
    val value = credentials.value(field)
    AppInputView(
        value = value,
        onValueChange = { text -> onValueChange(field, text) },
        modifier = Modifier.fillMaxWidth(),
        title = stringResource(AiImplRes.string.ai_speech_api_key),
        enabled = LocalSpeechForm.current.enabled,
        required = required,
        errorMessage = LocalSpeechForm.current.errors[SpeechField.Key]?.message().orEmpty(),
        showClearButton = true,
        showPasswordToggle = true,
        initialPasswordVisible = false,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

/**
 * 服务地址字段。
 *
 * 留空时使用所选地域或服务商的官方地址，占位提示展示默认地址格式。
 *
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @param field 对应地址字段
 * @param required 是否必须手动填写地址
 * @param hint 占位提示，默认通用提示
 * @author Joker.X
 */
@Composable
internal fun AiSpeechBaseUrlField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String = stringResource(AiImplRes.string.ai_speech_base_url_hint),
    field: SpeechField = SpeechField.Endpoint,
    required: Boolean = true,
) {
    AiSpeechInputField(
        value = value,
        onValueChange = onValueChange,
        labelRes = if (field == SpeechField.OssEndpoint) AiImplRes.string.ai_speech_oss_endpoint else AiImplRes.string.ai_speech_base_url,
        label = hint,
        field = field,
        required = required,
        keyboardType = KeyboardType.Uri,
    )
}

/**
 * 语音配置说明文本。
 *
 * @param text 说明文本
 * @author Joker.X
 */
@Composable
internal fun AiSpeechNote(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.LABEL,
        color = AppColors.onSurfaceSecondary,
        modifier = Modifier.padding(horizontal = SpacePaddingLarge),
    )
}

/**
 * 下拉选择项。
 *
 * @param titleRes 标题资源
 * @param items 选项文案
 * @param itemSummaries 选项摘要文案，与 [items] 逐项对应；为空或某项为 null 时该项不展示摘要
 * @param selectedIndex 选中下标
 * @param onSelectedIndexChange 选中变化回调
 * @param enabled 是否可操作
 * @param summary 摘要文案，为空时不展示；用于补充当前服务商固定使用的协议模型
 * @param iconRes 行首图标资源，为空时不展示图标
 * @author Joker.X
 */
@Composable
internal fun AiSpeechDropdown(
    @StringRes titleRes: Int,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    enabled: Boolean = true,
    summary: String? = null,
    iconRes: Int? = null,
    itemSummaries: List<String?> = emptyList(),
) {
    AppDropdownPreference(
        items = items,
        selectedIndex = selectedIndex.coerceAtLeast(0),
        // 未提供摘要的选项不显示占位副标题。
        itemSummaries = itemSummaries.map { it?.takeIf(String::isNotBlank) },
        title = stringResource(titleRes),
        summary = summary,
        startAction = iconRes?.let { res -> { AppPreferenceIcon(res) } },
        enabled = enabled && LocalSpeechForm.current.enabled,
        onSelectedIndexChange = onSelectedIndexChange,
    )
}

/**
 * 语音设置表单字段浅色/深色预览。
 *
 * 覆盖普通输入、密钥输入、接口地址与下拉选择四种字段。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSettingsFieldsPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AiSpeechInputField(
                value = PreviewSpeechText,
                onValueChange = {},
                labelRes = AiImplRes.string.ai_speech_base_url,
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.QWEN_TTS,
                credentials = PreviewSpeechFieldsCredentials,
                onValueChange = { _, _ -> },
            )
            AiSpeechBaseUrlField(value = PreviewSpeechBaseUrl, onValueChange = {})
            AiSpeechDropdown(
                titleRes = AiImplRes.string.ai_speech_region,
                items = PreviewSpeechRegionItems,
                selectedIndex = 0,
                onSelectedIndexChange = {},
                summary = PreviewSpeechHint,
            )
        }
    }
}

/** 预览用示例文本。 */
private const val PreviewSpeechText = "你好，我是 DeftHand。"

/** 预览用接口地址。 */
private const val PreviewSpeechBaseUrl = "https://dashscope.aliyuncs.com"

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"

/** 预览用下拉选项。 */
private val PreviewSpeechRegionItems = listOf("北京", "新加坡")

/** 预览用说明文案。 */
private const val PreviewSpeechHint = "模型：qwen3-tts-flash"

/** 预览用凭据。 */
private val PreviewSpeechFieldsCredentials = AiSpeechCredentials(qwenTts = PreviewSpeechSecret)
