package com.joker.defthand.feature.user.impl.view

import android.app.Activity
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.user.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.user.api.navigation.UserNavigator
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.navigation.LocalSharedTransitionScope
import com.joker.defthand.core.ui.component.image.SharedElementAvatar
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.user.impl.viewmodel.ProfileViewModel
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.user.api.R as UserRes

/**
 * 个人中心路由
 *
 * @param avatarUrl 路由传入的头像地址，优先于 ViewModel 状态使用，避免共享元素闪烁
 * @param viewModel 个人中心 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ProfileRoute(
    avatarUrl: String = "",
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    // 收集用户信息
    val userInfo by viewModel.userInfo.collectAsState()
    // 共享元素转场所需的作用域，由 NavDisplay 在 NavEntry 内提供
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedContentScope = LocalNavAnimatedContentScope.current

    ProfileScreen(
        userInfo = userInfo,
        avatarUrl = avatarUrl,
        sharedTransitionScope = sharedTransitionScope,
        animatedContentScope = animatedContentScope,
        onNicknameClick = viewModel::onNicknameClick,
        onUpdatePasswordClick = viewModel::onUpdatePasswordClick,
        onBindEmailClick = { UserNavigator.toBindEmail() },
        onBindQqClick = {
            // QQ 授权需要 Activity 实例
            val activity = context as? Activity
            if (activity != null) {
                viewModel.startQQBind(activity)
            } else {
                AppSnackbar.show(CoreRes.string.start_qq_login_failed)
            }
        },
        onLogoutClick = viewModel::showLogoutConfirmDialog,
        onDeleteAccountClick = viewModel::showDeleteAccountConfirmDialog,
    )
}

/**
 * 个人中心页
 *
 * @param userInfo 用户信息
 * @param avatarUrl 路由传入的头像地址，优先使用
 * @param sharedTransitionScope 共享元素转场作用域
 * @param animatedContentScope 共享元素动画内容作用域
 * @param onNicknameClick 昵称点击回调
 * @param onUpdatePasswordClick 修改密码点击回调
 * @param onBindEmailClick 绑定邮箱点击回调
 * @param onBindQqClick 绑定 QQ 点击回调
 * @param onLogoutClick 退出登录点击回调
 * @param onDeleteAccountClick 注销账号点击回调
 * @author Joker.X
 */
@Composable
internal fun ProfileScreen(
    userInfo: User? = null,
    avatarUrl: String = "",
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null,
    onNicknameClick: () -> Unit = {},
    onUpdatePasswordClick: () -> Unit = {},
    onBindEmailClick: () -> Unit = {},
    onBindQqClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(UserRes.string.profile_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        ProfileContent(
            contentPadding = paddingValues,
            userInfo = userInfo,
            avatarUrl = avatarUrl,
            sharedTransitionScope = sharedTransitionScope,
            animatedContentScope = animatedContentScope,
            onNicknameClick = onNicknameClick,
            onUpdatePasswordClick = onUpdatePasswordClick,
            onBindEmailClick = onBindEmailClick,
            onBindQqClick = onBindQqClick,
            onLogoutClick = onLogoutClick,
            onDeleteAccountClick = onDeleteAccountClick,
        )
    }
}

/**
 * 个人中心内容
 *
 * @param contentPadding Scaffold 内容边距
 * @param userInfo 用户信息
 * @param avatarUrl 路由传入的头像地址，优先于 userInfo 使用
 * @param sharedTransitionScope 共享元素转场作用域
 * @param animatedContentScope 共享元素动画内容作用域
 * @param onNicknameClick 昵称点击回调
 * @param onUpdatePasswordClick 修改密码点击回调
 * @param onBindEmailClick 绑定邮箱点击回调
 * @param onBindQqClick 绑定 QQ 点击回调
 * @param onLogoutClick 退出登录点击回调
 * @param onDeleteAccountClick 注销账号点击回调
 * @author Joker.X
 */
@Composable
private fun ProfileContent(
    contentPadding: PaddingValues,
    userInfo: User?,
    avatarUrl: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
    onNicknameClick: () -> Unit,
    onUpdatePasswordClick: () -> Unit,
    onBindEmailClick: () -> Unit,
    onBindQqClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    val email = userInfo?.email
    val qqBound = !userInfo?.qqOpenid.isNullOrEmpty()
    // 路由参数优先：转场开始时用户信息尚未加载也能渲染同一张头像
    val displayAvatarUrl = avatarUrl.ifEmpty { userInfo?.avatarUrl.orEmpty() }

    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        // 基础资料
        item(key = "profile-basic-card") {
            AppCard {
                AppListGroup {
                    item(key = "profile-avatar") {
                        AppBasicComponent(
                            title = stringResource(UserRes.string.profile_avatar),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_user_circle) },
                            endActions = {
                                SharedElementAvatar(
                                    avatarUrl = displayAvatarUrl,
                                    size = 40.dp,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedContentScope = animatedContentScope,
                                )
                            },
                        )
                    }
                    item(key = "profile-nickname") {
                        AppArrowPreference(
                            title = stringResource(UserRes.string.profile_nickname),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_user) },
                            endActions = {
                                ProfileValueText(
                                    userInfo?.nickName?.takeIf { it.isNotBlank() }
                                        ?: stringResource(UserRes.string.not_set)
                                )
                            },
                            onClick = onNicknameClick,
                        )
                    }
                }
            }
        }

        // 账号信息
        item(key = "profile-account-title") {
            SectionHeading(titleResId = UserRes.string.account_info)
        }
        item(key = "profile-account-card") {
            AppCard {
                AppListGroup {
                    item(key = "profile-email") {
                        ProfileValueRow(
                            title = stringResource(UserRes.string.profile_email),
                            iconRes = CoreRes.drawable.ic_tabler_mail,
                            value = email?.takeIf { it.isNotBlank() }
                                ?: stringResource(UserRes.string.profile_email_unbound),
                            clickable = email.isNullOrEmpty(),
                            onClick = onBindEmailClick,
                        )
                    }
                    item(key = "profile-account-id") {
                        ProfileValueRow(
                            title = stringResource(UserRes.string.account_label),
                            iconRes = CoreRes.drawable.ic_tabler_id,
                            value = userInfo?.id?.toString() ?: stringResource(UserRes.string.not_set),
                        )
                    }
                }
            }
        }

        // 社交账号
        item(key = "profile-social-title") {
            SectionHeading(titleResId = UserRes.string.social_account)
        }
        item(key = "profile-social-card") {
            AppCard {
                AppListGroup {
                    item(key = "profile-wechat") {
                        // 微信绑定暂未开放，仅展示状态且不响应点击
                        ProfileValueRow(
                            title = stringResource(CoreRes.string.wechat),
                            iconRes = CoreRes.drawable.ic_tabler_brand_wechat,
                            value = stringResource(UserRes.string.profile_social_unavailable),
                        )
                    }
                    item(key = "profile-qq") {
                        ProfileValueRow(
                            title = stringResource(CoreRes.string.qq),
                            iconRes = CoreRes.drawable.ic_tabler_brand_qq,
                            value = if (qqBound) {
                                stringResource(UserRes.string.profile_bound)
                            } else {
                                stringResource(UserRes.string.go_bind)
                            },
                            clickable = !qqBound,
                            onClick = onBindQqClick,
                        )
                    }
                }
            }
        }

        // 安全
        item(key = "profile-security-title") {
            SectionHeading(titleResId = UserRes.string.security)
        }
        item(key = "profile-security-card") {
            AppCard {
                AppListGroup {
                    item(key = "profile-update-password") {
                        AppArrowPreference(
                            title = stringResource(UserRes.string.profile_update_password),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_lock) },
                            onClick = onUpdatePasswordClick,
                        )
                    }
                    item(key = "profile-delete-account") {
                        AppArrowPreference(
                            title = stringResource(UserRes.string.delete_account),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_trash) },
                            onClick = onDeleteAccountClick,
                        )
                    }
                }
            }
        }

        // 退出登录
        item {
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = onLogoutClick,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = SpaceVerticalLarge),
                    contentAlignment = Alignment.Center,
                ) {
                    AppText(
                        text = stringResource(UserRes.string.user_logout),
                        style = AppTextStyles.main,
                        color = AppColors.error,
                    )
                }
            }
        }
    }
}

/**
 * 带右侧取值的列表项
 *
 * 可点击时展示箭头并响应点击，否则仅展示标题与取值。
 *
 * @param title 标题
 * @param value 右侧取值文本
 * @param clickable 是否可点击
 * @param onClick 点击回调
 * @param iconRes 行首图标资源，为空时不展示图标
 * @author Joker.X
 */
@Composable
private fun ProfileValueRow(
    title: String,
    value: String,
    clickable: Boolean = false,
    onClick: () -> Unit = {},
    iconRes: Int? = null,
) {
    val endActions: @Composable RowScope.() -> Unit = {
        ProfileValueText(value)
    }
    // 行首图标复用设置项图标规格，行内只声明资源。
    val startAction: (@Composable () -> Unit)? = iconRes?.let { res ->
        { AppPreferenceIcon(res) }
    }
    if (clickable) {
        AppArrowPreference(
            title = title,
            startAction = startAction,
            endActions = endActions,
            onClick = onClick,
        )
    } else {
        AppBasicComponent(
            title = title,
            startAction = startAction,
            endActions = endActions,
        )
    }
}

/**
 * 列表项右侧取值文本
 *
 * @param text 取值文本
 * @author Joker.X
 */
@Composable
private fun ProfileValueText(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceContainerVariant,
    )
}

/**
 * 个人中心浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ProfileScreenPreview() {
    AppTheme {
        ProfileScreen(
            userInfo = User(
                id = 3,
                nickName = "Joker",
                email = "853230859@qq.com",
                qqOpenid = "******",
            ),
        )
    }
}

/**
 * 个人中心深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ProfileScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        ProfileScreen(
            userInfo = User(id = 3, nickName = "Joker"),
        )
    }
}
