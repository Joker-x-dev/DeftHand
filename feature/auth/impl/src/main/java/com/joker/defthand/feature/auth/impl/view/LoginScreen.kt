package com.joker.defthand.feature.auth.impl.view

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.SpaceEvenlyRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.LogoIcon
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.auth.api.component.UserAgreement
import com.joker.defthand.feature.auth.api.component.*
import com.joker.defthand.feature.auth.impl.viewmodel.LoginViewModel
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 登录主页路由
 *
 * @param viewModel 登录页 ViewModel
 * @author Joker.X
 */
@Composable
internal fun LoginRoute(
    viewModel: LoginViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    LoginScreen(
        onWechatLoginClick = viewModel::onWechatLoginClick,
        onAlipayLoginClick = viewModel::onAlipayLoginClick,
        onQQLogin = {
            // QQ 授权需要 Activity 实例
            val activity = context as? Activity
            if (activity != null) {
                viewModel.startQQLogin(activity)
            }
        },
    )
}

/**
 * 登录主页
 *
 * @param onWechatLoginClick 微信登录点击回调
 * @param onAlipayLoginClick 支付宝登录点击回调
 * @param onQQLogin QQ 登录点击回调
 * @author Joker.X
 */
@Composable
internal fun LoginScreen(
    onWechatLoginClick: () -> Unit = {},
    onAlipayLoginClick: () -> Unit = {},
    onQQLogin: () -> Unit = {},
) {
    AppScaffold(
        titleText = "",
        onBackClick = { navigateBack() },
    ) { _ ->
        LoginContentView(
            onWechatLoginClick = onWechatLoginClick,
            onAlipayLoginClick = onAlipayLoginClick,
            onQQLogin = onQQLogin,
        )
    }
}

/**
 * 登录主页内容
 *
 * @param onWechatLoginClick 微信登录点击回调
 * @param onAlipayLoginClick 支付宝登录点击回调
 * @param onQQLogin QQ 登录点击回调
 * @author Joker.X
 */
@Composable
private fun LoginContentView(
    onWechatLoginClick: () -> Unit,
    onAlipayLoginClick: () -> Unit,
    onQQLogin: () -> Unit,
) {
    // 预览环境直接展示内容，避免动画未播放导致预览空白
    val inPreview = LocalInspectionMode.current
    // 记录动画是否已播放，避免配置变更后重复入场
    val isAnimationPlayed = rememberSaveable { mutableStateOf(false) }
    val animationState = remember {
        MutableTransitionState(isAnimationPlayed.value || inPreview)
    }
    LaunchedEffect(Unit) {
        animationState.targetState = true
        isAnimationPlayed.value = true
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 顶部 Logo，自上方滑入
        AnimatedVisibility(
            visibleState = animationState,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            ),
        ) {
            Box(
                modifier = Modifier.padding(top = 80.dp, bottom = 30.dp),
                contentAlignment = Alignment.Center,
            ) {
                LogoIcon(size = 120.dp)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 底部登录操作区，自下方升入
        AnimatedVisibility(
            visibleState = animationState,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 500, delayMillis = 100),
            ),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 验证码登录（主操作）
                AppButton(text = stringResource(AuthRes.string.sms_login),
                    onClick = { AuthNavigator.toSmsLogin() },
                    modifier = Modifier.fillMaxWidth()
                )

                SpaceVerticalXLarge()

                // 账号密码登录（次要操作）
                AppButton(text = stringResource(AuthRes.string.account_login),
                    onClick = { AuthNavigator.toAccountLogin() },
                    modifier = Modifier.fillMaxWidth(),
                    style = AppButtonStyle.OUTLINED
                )

                Spacer(modifier = Modifier.height(48.dp))

                AppText(
                    text = stringResource(AuthRes.string.other_login_methods),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceContainerVariant,
                )

                SpaceVerticalXLarge()

                // 第三方登录
                SpaceEvenlyRow {
                    ThirdPartyLoginButton(
                        iconRes = AuthRes.drawable.ic_wechat,
                        name = stringResource(CoreRes.string.wechat),
                        onClick = onWechatLoginClick,
                    )
                    ThirdPartyLoginButton(
                        iconRes = AuthRes.drawable.ic_qq,
                        name = stringResource(CoreRes.string.qq),
                        onClick = onQQLogin,
                    )
                    ThirdPartyLoginButton(
                        iconRes = AuthRes.drawable.ic_alipay,
                        name = stringResource(AuthRes.string.alipay),
                        onClick = onAlipayLoginClick,
                    )
                }

                // 用户协议
                UserAgreement(
                    modifier = Modifier.padding(top = 32.dp),
                    centerAlignment = true,
                    onUserAgreementClick = { CommonNavigator.toLegalDoc(CommonNavigator.USER_AGREEMENT_KEY) },
                    onPrivacyPolicyClick = { CommonNavigator.toLegalDoc(CommonNavigator.PRIVACY_POLICY_KEY) },
                )
            }
        }
    }
}

/**
 * 第三方登录按钮
 *
 * @param iconRes 图标资源 ID
 * @param name 平台名称
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun ThirdPartyLoginButton(
    iconRes: Int,
    name: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(32.dp)
                .clickable(onClick = onClick),
        )
        AppText(
            text = name,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
}

/**
 * 登录主页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun LoginScreenPreview() {
    AppTheme {
        LoginScreen()
    }
}

/**
 * 登录主页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun LoginScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        LoginScreen()
    }
}
