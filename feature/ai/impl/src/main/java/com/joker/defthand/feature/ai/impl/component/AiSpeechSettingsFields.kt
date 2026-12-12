package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音设置页通用字段。
 *
 * 收敛文本、密钥、地址与下拉四类输入：文本与密钥使用卡片式输入，密钥的明文查看由卡片自带的密码
 * 显隐负责；下拉使用统一下拉设置项。各服务商分区只声明字段与取值，不重复实现输入框与遮蔽逻辑。
 *
 * @author Joker.X
 */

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
) {
    AppInputView(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        title = stringResource(labelRes),
        label = label,
        enabled = enabled,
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
 * 已保存的密钥默认遮蔽，由卡片自带的密码显隐切换明文；下方说明密钥只保存在本机，
 * 并提供清除入口，便于更换服务商后立刻失效旧密钥。
 *
 * @param field 凭据字段
 * @param credentials 语音凭据
 * @param onValueChange 凭据变化回调
 * @param onClear 清除回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSecretField(
    field: AiSpeechCredentialField,
    credentials: AiSpeechCredentials,
    onValueChange: (AiSpeechCredentialField, String) -> Unit,
    onClear: (AiSpeechCredentialField) -> Unit,
) {
    val value = credentials.value(field)
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
        AppInputView(
            value = value,
            onValueChange = { text -> onValueChange(field, text) },
            title = stringResource(AiImplRes.string.ai_speech_api_key),
            showClearButton = true,
            showPasswordToggle = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        // 凭据状态行：说明密钥只保存在本机，并给出清除入口。
        Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
            AppText(
                text = stringResource(
                    if (value.isBlank()) {
                        AiImplRes.string.ai_speech_key_missing
                    } else {
                        AiImplRes.string.ai_speech_key_configured
                    },
                ),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceSecondary,
                modifier = Modifier.padding(start = SpaceHorizontalMedium),
            )
            if (value.isNotBlank()) {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_speech_key_clear),
                    onClick = { onClear(field) },
                    tone = AppTextButtonTone.FILLED,
                )
            }
        }
    }
}

/**
 * 服务地址字段。
 *
 * 留空时使用所选地域的官方地址，该说明作为占位提示放在输入卡片内部。
 *
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechBaseUrlField(value: String, onValueChange: (String) -> Unit) {
    AiSpeechInputField(
        value = value,
        onValueChange = onValueChange,
        labelRes = AiImplRes.string.ai_speech_base_url,
        label = stringResource(AiImplRes.string.ai_speech_base_url_hint),
        keyboardType = KeyboardType.Uri,
    )
}

/**
 * 下拉选择项。
 *
 * @param titleRes 标题资源
 * @param items 选项文案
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
) {
    AppDropdownPreference(
        items = items,
        selectedIndex = selectedIndex.coerceAtLeast(0),
        title = stringResource(titleRes),
        summary = summary,
        startAction = iconRes?.let { res -> { AppPreferenceIcon(res) } },
        enabled = enabled,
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
                onClear = {},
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
