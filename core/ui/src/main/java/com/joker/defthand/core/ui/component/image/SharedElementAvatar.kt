package com.joker.defthand.core.ui.component.image

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.navigation.LocalSharedTransitionScope
import io.github.suqi8.coui.kmp.basic.Icon
import com.joker.defthand.core.designsystem.theme.AppColors

/** 用户头像在页面间的共享元素键。 */
const val USER_AVATAR_SHARED_KEY = "user_avatar"

/**
 * 共享元素头像组件。
 *
 * 外层容器只负责尺寸与共享元素修饰符，圆形裁剪放在内部图片上，
 * 共享元素过渡动画期间能正确渲染圆角。有头像地址时统一固定图片加载参数：
 * 以地址作为占位缓存键、禁用硬件位图、关闭交叉淡入淡出，
 * 保证转场过程中复用同一张位图，不会闪现占位图或默认头像。
 *
 * @param avatarUrl 用户头像地址，为空时显示默认头像
 * @param size 头像大小
 * @param onClick 点击头像的回调
 * @param sharedTransitionScope 共享转换作用域，为空时回退到 CompositionLocal 提供的作用域
 * @param animatedContentScope 动画内容作用域
 * @param sharedElementKey 共享元素键，用于匹配两个页面的共享元素
 * @param modifier 修饰符
 * @author Joker.X
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedElementAvatar(
    avatarUrl: String? = null,
    size: Dp = 36.dp,
    onClick: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null,
    sharedElementKey: String = USER_AVATAR_SHARED_KEY,
    modifier: Modifier = Modifier,
) {
    val hasAvatar = !avatarUrl.isNullOrEmpty()
    val resolvedScope = sharedTransitionScope ?: LocalSharedTransitionScope.current

    Box(
        modifier = modifier
            .size(size)
            .let { mod ->
                if (onClick != null) mod.clickable { onClick() } else mod
            }
            .then(
                if (resolvedScope != null && animatedContentScope != null) {
                    with(resolvedScope) {
                        Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = sharedElementKey),
                            animatedVisibilityScope = animatedContentScope,
                        )
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (hasAvatar) {
            // 头像地址同时作为占位图缓存键，避免转场时先渲染占位图
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(avatarUrl)
                    .placeholderMemoryCacheKey(avatarUrl)
                    .allowHardware(false)
                    .crossfade(false)
                    .build(),
                contentDescription = stringResource(R.string.default_avatar),
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        } else {
            // 默认头像图标：裁剪放在内层 Box 上，两个页面渲染完全一致的内容
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(AppColors.onSurfaceVariantSummary.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_avatar_placeholder),
                    contentDescription = stringResource(R.string.default_avatar),
                    modifier = Modifier.size(size * 0.5f),
                    tint = AppColors.onSurfaceVariantSummary.copy(alpha = 0.5f),
                )
            }
        }
    }
}
