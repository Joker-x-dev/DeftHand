package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.impl.viewmodel.LocalStorageViewModel
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 本地存储示例路由
 *
 * @param viewModel Hilt 注入的 LocalStorageViewModel
 * @author Joker.X
 */
@Composable
fun LocalStorageRoute(
    viewModel: LocalStorageViewModel = hiltViewModel()
) {
    // 收集用户 ID 输入状态
    val userId by viewModel.userId.collectAsState()
    // 收集昵称输入状态
    val nickName by viewModel.nickName.collectAsState()
    // 收集头像链接输入状态
    val avatar by viewModel.avatar.collectAsState()
    // 收集当前已保存的用户信息
    val user by viewModel.user.collectAsState()

    LocalStorageScreen(
        userId = userId,
        nickName = nickName,
        avatar = avatar,
        user = user,
        onUserIdChange = viewModel::onUserIdChange,
        onNickNameChange = viewModel::onNickNameChange,
        onAvatarChange = viewModel::onAvatarChange,
        onSaveUser = viewModel::saveUser,
        onClearUser = viewModel::clearUser,
        onReloadUser = viewModel::loadUser
    )
}

/**
 * 本地存储示例界面
 *
 * @param userId 用户 ID 输入值
 * @param nickName 用户昵称输入值
 * @param avatar 头像链接输入值
 * @param user 当前已保存的用户信息
 * @param onUserIdChange 用户 ID 文本变化回调
 * @param onNickNameChange 昵称文本变化回调
 * @param onAvatarChange 头像文本变化回调
 * @param onSaveUser 保存用户信息
 * @param onClearUser 清除用户信息
 * @param onReloadUser 重新读取用户信息
 * @author Joker.X
 */
@Composable
fun LocalStorageScreen(
    userId: String = "",
    nickName: String = "",
    avatar: String = "",
    user: User? = null,
    onUserIdChange: (String) -> Unit = {},
    onNickNameChange: (String) -> Unit = {},
    onAvatarChange: (String) -> Unit = {},
    onSaveUser: () -> Unit = {},
    onClearUser: () -> Unit = {},
    onReloadUser: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.storage_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        LocalStorageContent(
            contentPadding = paddingValues,
            userId = userId,
            nickName = nickName,
            avatar = avatar,
            user = user,
            onUserIdChange = onUserIdChange,
            onNickNameChange = onNickNameChange,
            onAvatarChange = onAvatarChange,
            onSaveUser = onSaveUser,
            onClearUser = onClearUser,
            onReloadUser = onReloadUser
        )
    }
}

/**
 * 本地存储页面内容
 *
 * @param userId 用户 ID 输入
 * @param nickName 昵称输入
 * @param avatar 头像输入
 * @param user 已保存的用户信息
 * @param onUserIdChange 用户 ID 更新回调
 * @param onNickNameChange 昵称更新回调
 * @param onAvatarChange 头像更新回调
 * @param onSaveUser 保存用户
 * @param onClearUser 清除用户
 * @param onReloadUser 重新读取用户
 * @author Joker.X
 */
@Composable
private fun LocalStorageContent(
    contentPadding: PaddingValues,
    userId: String,
    nickName: String,
    avatar: String,
    user: User?,
    onUserIdChange: (String) -> Unit,
    onNickNameChange: (String) -> Unit,
    onAvatarChange: (String) -> Unit,
    onSaveUser: () -> Unit,
    onClearUser: () -> Unit,
    onReloadUser: () -> Unit
) {
    // 本地用户信息展示文案
    val userText = user?.let {
        // 昵称为空时使用的展示文案
        val name = it.nickName ?: stringResource(DemoRes.string.storage_no_nickname)
        // 头像为空时使用的展示文案
        val avatarUrl = it.avatarUrl ?: stringResource(DemoRes.string.storage_no_avatar)
        stringResource(DemoRes.string.storage_user_info_format, it.id, name, avatarUrl)
    } ?: stringResource(DemoRes.string.storage_empty_user)

    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        // 标题与表单分成两个懒加载条目，页面首组标题不叠加顶部区块间距。
        item(key = "storage-title") {
            SectionHeading(
                titleResId = DemoRes.string.storage_demo_title,
                topSpacing = 0.dp,
            )
        }
        item(key = "storage-description") {
            AppText(
                text = stringResource(DemoRes.string.storage_demo_description),
                color = AppColors.onSurfaceContainerVariant,
                level = AppTextLevel.SECONDARY,
                modifier = Modifier.padding(horizontal = SpacePaddingLarge),
            )
        }
        // 三个字段都是单行卡片式输入，卡片绘制与标题行由 COUI 负责。
        item(key = "storage-user-id") {
            AppInputView(
                value = userId,
                onValueChange = onUserIdChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(DemoRes.string.storage_user_id),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
        }
        item(key = "storage-nickname") {
            AppInputView(
                value = nickName,
                onValueChange = onNickNameChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(DemoRes.string.storage_nickname),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
        }
        item(key = "storage-avatar") {
            AppInputView(
                value = avatar,
                onValueChange = onAvatarChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(DemoRes.string.storage_avatar_url),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
        item(key = "storage-actions") {
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.End)
            ) {
                AppTextButton(text = stringResource(DemoRes.string.storage_reload), onClick = onReloadUser, tone = AppTextButtonTone.FILLED)
                AppTextButton(text = stringResource(DemoRes.string.storage_clear), onClick = onClearUser, tone = AppTextButtonTone.FILLED)
                AppButton(text = stringResource(DemoRes.string.storage_save), onClick = onSaveUser, enabled = userId.isNotBlank(), style = AppButtonStyle.OUTLINED)
            }
        }
        // 读取结果单独成段，用区块标题代替分隔线区分输入区与展示区。
        item(key = "storage-saved-title") {
            SectionHeading(titleResId = DemoRes.string.storage_saved_title)
        }
        item(key = "storage-saved") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppText(
                    text = userText,
                    color = AppColors.onSurfaceSecondary,
                    level = AppTextLevel.SECONDARY,
                    modifier = Modifier.padding(SpacePaddingLarge),
                )
            }
        }
    }
}

/**
 * 本地存储界面浅色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun LocalStoragePreview() {
    AppTheme {
        LocalStorageScreen(
            userId = "1",
            nickName = "预览用户",
            avatar = "https://example.com/avatar.png",
            user = User(id = 1, nickName = "预览用户", avatarUrl = null)
        )
    }
}

/**
 * 本地存储界面深色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun LocalStoragePreviewDark() {
    AppTheme(darkTheme = true) {
        LocalStorageScreen(
            userId = "1",
            nickName = "预览用户",
            avatar = "https://example.com/avatar.png",
            user = User(id = 1, nickName = "预览用户", avatarUrl = null)
        )
    }
}
