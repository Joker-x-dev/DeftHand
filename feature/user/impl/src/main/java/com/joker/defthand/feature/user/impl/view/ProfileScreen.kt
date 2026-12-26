package com.joker.defthand.feature.user.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.user.api.navigation.UserNavigator
import com.joker.defthand.core.navigation.LocalSharedTransitionScope
import com.joker.defthand.core.ui.component.image.SharedElementAvatar
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.user.impl.viewmodel.ProfileViewModel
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
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    val email = userInfo?.email
    // 路由参数优先：转场开始时用户信息尚未加载也能渲染同一张头像
    val displayAvatarUrl = avatarUrl.ifEmpty { userInfo?.avatarUrl.orEmpty() }

    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        // 基础资料
        animatedPageItem(key = "profile-basic-card") {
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
                        AppBasicComponent(
                            title = stringResource(UserRes.string.profile_nickname),
                            summary = userInfo?.nickName?.takeIf { it.isNotBlank() }
                                ?: stringResource(UserRes.string.not_set),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_user) },
                            onClick = onNicknameClick,
                        )
                    }
                }
            }
        }

        // 账号信息
        animatedPageItem(key = "profile-account-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(UserRes.string.account_info))
                AppCard {
                    AppListGroup {
                        item(key = "profile-email") {
                            if (email.isNullOrEmpty()) {
                                AppArrowPreference(
                                    title = stringResource(UserRes.string.profile_email),
                                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_mail) },
                                    summary = stringResource(UserRes.string.profile_email_unbound),
                                    onClick = onBindEmailClick,
                                )
                            } else {
                                AppBasicComponent(
                                    title = stringResource(UserRes.string.profile_email),
                                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_mail) },
                                    summary = email,
                                )
                            }
                        }
                        item(key = "profile-account-id") {
                            AppBasicComponent(
                                title = stringResource(UserRes.string.account_label),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_id) },
                                summary = userInfo?.id?.toString() ?: stringResource(UserRes.string.not_set),
                            )
                        }
                    }
                }
            }
        }

        // 安全
        animatedPageItem(key = "profile-security-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(UserRes.string.security))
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
                            AppBasicComponent(
                                title = stringResource(UserRes.string.delete_account),
                                titleColor = AppColors.error,
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_trash) },
                                onClick = onDeleteAccountClick,
                            )
                        }
                    }
                }
            }
        }

        // 退出登录
        animatedPageItem(key = "profile-logout") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = stringResource(UserRes.string.user_logout),
                    titleColor = AppColors.error,
                    onClick = onLogoutClick,
                )
            }
        }
    }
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
