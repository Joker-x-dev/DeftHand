package com.joker.defthand.core.ui.component.icon

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.suqi8.coui.kmp.squircle.squircleClip
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/**
 * 应用图标尺寸层级。
 *
 * @param size 图标边长
 * @author Joker.X
 */
enum class AppIconSize(val size: Dp) {
    /** 列表行内图标。 */
    SMALL(34.dp),

    /** 卡片头部图标。 */
    MEDIUM(44.dp),
}

/**
 * 应用图标。
 *
 * 图标存在时展示真实应用图标，缺失时回退为「首字标记 + 圆角容器」，
 * 用于应用列表、应用配置、订阅应用等场景统一表达应用身份。
 *
 * @param name 应用名称，用于生成回退标记
 * @param icon 应用图标位图，为空时展示回退标记
 * @param modifier 修饰符
 * @param size 图标尺寸层级
 * @author Joker.X
 */
@Composable
fun AppIcon(
    name: String,
    icon: ImageBitmap?,
    modifier: Modifier = Modifier,
    size: AppIconSize = AppIconSize.SMALL,
) {
    Box(
        modifier = modifier.size(size.size),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = name,
                // 平滑圆角裁剪：关闭平滑圆角时自动回退为圆弧圆角。
                modifier = Modifier
                    .size(size.size)
                    .squircleClip(cornerRadius = RadiusMedium),
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size.size)
                    .squircleSurface(
                        color = AppColors.surfaceContainerHighest,
                        cornerRadius = RadiusMedium,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppText(
                    text = name.firstOrNull()?.toString().orEmpty(),
                    level = if (size == AppIconSize.MEDIUM) {
                        AppTextLevel.BODY
                    } else {
                        AppTextLevel.CAPTION
                    },
                    color = AppColors.onSurfaceContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * 将应用图标转换为可组合的位图
 *
 * 图标转换结果按图标实例缓存，避免每次重组都重新绘制位图。
 *
 * @param drawable 应用图标，为空时返回 null
 * @return 可直接用于 [Image] 的位图，输入为空时返回 null
 * @author Joker.X
 */
@Composable
fun rememberAppIcon(drawable: android.graphics.drawable.Drawable?): ImageBitmap? {
    if (drawable == null) return null
    return key(drawable) {
        remember(drawable) {
            runCatching {
                drawable.toBitmap(
                    width = drawable.intrinsicWidth.coerceAtLeast(1),
                    height = drawable.intrinsicHeight.coerceAtLeast(1),
                ).asImageBitmap()
            }.getOrNull()
        }
    }
}

/** 应用图标位图缓存，避免滚动列表时重复解码。 */
private val packageIconCache = LruCache<String, ImageBitmap>(ICON_CACHE_CAPACITY)

/** 应用图标位图标定尺寸，越小越省内存。 */
private const val ICON_BITMAP_SIZE_PX = 96

/** 应用图标位图缓存容量。 */
private const val ICON_CACHE_CAPACITY = 128

/**
 * 按包名异步加载应用图标。
 *
 * 图标在 IO 线程解码后写入进程级缓存，列表滚动时命中缓存不再重复解码；
 * 应用不存在或解码失败时返回 null，由 [AppIcon] 回退为首字标记。
 *
 * @param packageName 应用包名
 * @return 应用图标位图，缺失时返回 null
 * @author Joker.X
 */
@Composable
fun rememberAppIconByPackage(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(initialValue = packageIconCache.get(packageName), packageName) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawable.toBitmap(ICON_BITMAP_SIZE_PX, ICON_BITMAP_SIZE_PX).asImageBitmap()
            }.getOrNull()?.also { packageIconCache.put(packageName, it) }
        }
    }.value
}

/**
 * 应用图标预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppIconPreview() {
    AppTheme {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(name = "小红书", icon = null, size = AppIconSize.SMALL)
            Spacer(modifier = Modifier.width(SpaceHorizontalMedium))
            AppIcon(name = "微信", icon = null, size = AppIconSize.MEDIUM)
        }
    }
}
