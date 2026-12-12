package com.joker.defthand.feature.auth.api.component

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.designsystem.component.CenterRow
import com.joker.defthand.core.designsystem.component.StartRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 用户协议组件
 * 展示登录前必须同意的用户协议与隐私政策链接
 *
 * @param modifier 外部修饰符
 * @param prefix 协议前缀文本，为空时使用默认文案
 * @param centerAlignment 是否居中对齐
 * @param onUserAgreementClick 用户协议点击回调
 * @param onPrivacyPolicyClick 隐私政策点击回调
 * @author Joker.X
 */
@Composable
fun UserAgreement(
    modifier: Modifier = Modifier,
    prefix: String = "",
    centerAlignment: Boolean = false,
    onUserAgreementClick: () -> Unit = {},
    onPrivacyPolicyClick: () -> Unit = {},
) {
    val prefixText = prefix.ifEmpty { stringResource(AuthRes.string.login_agreement_prefix) }

    if (centerAlignment) {
        CenterRow(modifier = modifier) {
            AgreementContent(
                prefixText = prefixText,
                onUserAgreementClick = onUserAgreementClick,
                onPrivacyPolicyClick = onPrivacyPolicyClick,
            )
        }
    } else {
        StartRow(modifier = modifier) {
            AgreementContent(
                prefixText = prefixText,
                onUserAgreementClick = onUserAgreementClick,
                onPrivacyPolicyClick = onPrivacyPolicyClick,
            )
        }
    }
}

/**
 * 用户协议内容
 *
 * @param prefixText 前缀文本
 * @param onUserAgreementClick 用户协议点击回调
 * @param onPrivacyPolicyClick 隐私政策点击回调
 * @author Joker.X
 */
@Composable
private fun AgreementContent(
    prefixText: String,
    onUserAgreementClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit,
) {
    AppText(
        text = prefixText,
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceContainerVariant,
    )
    AppText(
        text = stringResource(AuthRes.string.user_agreement),
        level = AppTextLevel.CAPTION,
        color = AppColors.primary,
        modifier = Modifier.clickable(onClick = onUserAgreementClick),
    )
    AppText(
        text = stringResource(AuthRes.string.and),
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceContainerVariant,
    )
    AppText(
        text = stringResource(AuthRes.string.privacy_policy),
        level = AppTextLevel.CAPTION,
        color = AppColors.primary,
        modifier = Modifier.clickable(onClick = onPrivacyPolicyClick),
    )
}
