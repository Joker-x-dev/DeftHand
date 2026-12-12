package com.joker.defthand.feature.auth.api.component

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 图形验证码输入状态。
 *
 * 由 [showCaptchaDialog] 在弹窗之外持有，使内容与弹窗标准按钮槽共享同一份输入与错误状态；
 * 刷新验证码时重新创建，输入随之清空。
 *
 * @author Joker.X
 */
@Stable
private class CaptchaInputState {
    /** 当前输入的图形验证码。 */
    var code by mutableStateOf("")

    /** 是否处于输入不足的错误状态。 */
    var isError by mutableStateOf(false)
}

/**
 * 展示图形验证码输入对话框。
 *
 * 基于通用内容槽 [AppDialogState.showContent] 的验证码封装：内容只负责输入框与验证码图片，
 * 确认动作放入弹窗标准按钮槽，避免输入框、图片与按钮挤在同一行。业务层只需传入验证码与回调，
 * 无需在页面或 ViewModel 中维护弹窗开关、验证码输入变量以及关闭方法。
 *
 * ```kotlin
 * showCaptchaDialog(
 *     captcha = captcha,
 *     onConfirm = { code -> sendVerificationCode(code) },
 *     onRefresh = { getCaptcha() },
 * )
 * ```
 *
 * @param captcha 当前验证码数据
 * @param onConfirm 用户确认回调，参数为用户输入的验证码
 * @param onRefresh 刷新验证码回调
 * @param title 弹窗标题，默认使用安全验证文案
 * @author Joker.X
 */
fun showCaptchaDialog(
    captcha: Captcha,
    onConfirm: (String) -> Unit,
    onRefresh: () -> Unit = {},
    title: String = AppDialogState.resolveString(AuthRes.string.security_verification),
) {
    // 状态在弹窗内容与按钮槽之间共享，刷新验证码时重新创建以清空输入。
    val state = CaptchaInputState()

    AppDialogState.showContent(
        title = title,
        content = {
            CaptchaInputContent(
                captcha = captcha,
                code = state.code,
                onCodeChange = { newValue ->
                    state.code = newValue
                    state.isError = false
                },
                isError = state.isError,
                onRefresh = onRefresh,
            )
        },
        actions = listOf(
            AppDialogAction(
                text = AppDialogState.resolveString(AuthRes.string.complete_verification),
                isPrimary = true,
                onClick = {
                    // 输入不足 4 位时保留弹窗并触发错误态，完整输入后关闭弹窗再提交。
                    if (state.code.length == 4) {
                        AppDialogState.hide()
                        onConfirm(state.code)
                    } else {
                        state.isError = true
                    }
                },
            ),
        ),
    )
}

/**
 * 图形验证码输入内容。
 *
 * 单行内容：验证码输入框占满弹窗内容的可用宽度，图形验证码图片放在输入框尾部槽位，
 * 与输入文字共享同一行与同一条下划线，点击图片触发刷新；图片宽度由尾部槽位约束，
 * 输入区按剩余宽度收缩，不会溢出弹窗卡片。
 * 确认按钮由 [showCaptchaDialog] 放入弹窗标准按钮槽，不在本内容中绘制。
 *
 * @param captcha 当前验证码数据
 * @param code 当前输入的验证码
 * @param onCodeChange 验证码变更回调
 * @param onRefresh 刷新验证码回调
 * @param isError 是否处于输入不足的错误状态
 * @param modifier 外部修饰符
 * @author Joker.X
 */
@Composable
fun CaptchaInputContent(
    captcha: Captcha,
    code: String,
    onCodeChange: (String) -> Unit,
    onRefresh: () -> Unit = {},
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    AppTextField(
        value = code,
        onValueChange = { newValue ->
            // 图形验证码仅允许 4 位数字
            if (newValue.length <= 4 && (newValue.isEmpty() || newValue.all { it.isDigit() })) {
                onCodeChange(newValue)
            }
        },
        modifier = modifier.fillMaxWidth(),
        placeholder = stringResource(AuthRes.string.image_captcha_hint),
        isError = isError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        // 图形验证码贴在输入框尾部，与输入文字同行同下划线；点击图片刷新。
        trailing = { CaptchaImage(captcha = captcha, onRefresh = onRefresh) },
    )
}

/**
 * 图形验证码图片
 * 解析后端返回的 base64 图片数据并展示，点击可刷新
 *
 * @param captcha 验证码数据
 * @param onRefresh 刷新回调
 * @param modifier 外部修饰符
 * @author Joker.X
 */
@Composable
fun CaptchaImage(
    captcha: Captcha,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (captcha.data.isBlank()) {
        CaptchaPlaceholder(modifier = modifier, onRefresh = onRefresh)
        return
    }

    // 去除 data URI 前缀，仅保留 base64 数据
    val pureBase64 = if (captcha.data.contains("base64,")) {
        captcha.data.substringAfter("base64,")
    } else {
        captcha.data
    }

    val decodedBytes = try {
        Base64.decode(pureBase64, Base64.DEFAULT)
    } catch (e: Exception) {
        Log.e("CaptchaImage", "Base64 解码失败: ${e.message}")
        null
    }

    val bitmap = decodedBytes?.takeIf { it.isNotEmpty() }?.let {
        try {
            BitmapFactory.decodeByteArray(it, 0, it.size)
        } catch (e: Exception) {
            Log.e("CaptchaImage", "位图创建失败: ${e.message}")
            null
        }
    }

    if (bitmap == null) {
        CaptchaPlaceholder(modifier = modifier, onRefresh = onRefresh)
        return
    }

    Image(
        painter = BitmapPainter(bitmap.asImageBitmap()),
        contentDescription = stringResource(AuthRes.string.image_captcha_description),
        modifier = modifier
            .height(40.dp)
            .width(120.dp)
            .clickable(onClick = onRefresh),
    )
}

/**
 * 点击刷新的验证码占位区域
 *
 * @param modifier 外部修饰符
 * @param onRefresh 刷新回调
 * @author Joker.X
 */
@Composable
private fun CaptchaPlaceholder(
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(40.dp)
            .width(120.dp)
            .background(AppColors.secondaryContainer)
            .clickable(onClick = onRefresh),
    ) {
        AppText(
            text = stringResource(AuthRes.string.refresh_captcha),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceContainerVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 图形验证码输入内容浅色 + 深色预览。
 *
 * 按弹窗内边距收窄可用宽度，验证两行内容不会越出卡片。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun CaptchaInputContentPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .width(312.dp)
                .padding(horizontal = SpaceHorizontalXLarge)
                .background(AppColors.surface)
                .padding(SpaceVerticalSmall),
        ) {
            CaptchaInputContent(
                captcha = Captcha(),
                code = "1234",
                onCodeChange = {},
                onRefresh = {},
            )
        }
    }
}
