// Copyright 2025, compose-coui-ui contributors
// SPDX-License-Identifier: Apache-2.0

package androidx.navigation3.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// [DeftHand] 合并上游 expect/actual 为 Android 单实现，多窗口判断不依赖 activity-compose。

/** 当前设备是否处于多窗口模式。 */
@Composable
fun isInMultiWindowMode(): Boolean = findActivity(LocalView.current.context)
    ?.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.N }
    ?.isInMultiWindowMode == true

/** 当前设备屏幕的圆角半径。 */
@Composable
fun getRoundedCorner(): Dp = getSystemCornerRadius()

/** 沿 Context 包装链查找宿主 Activity。 */
private tailrec fun findActivity(context: Context?): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findActivity(context.baseContext)
    else -> null
}

/** 读取系统圆角半径，旧版本回退到厂商暴露的 dimen 资源。 */
@SuppressLint("NewApi")
@Composable
private fun getSystemCornerRadius(): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val insets = LocalView.current.rootWindowInsets

    val roundedCornerRadius = remember(context, insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius
                ?.takeIf { it > 0 }
                ?: getCornerRadiusBottom(context)
        } else {
            getCornerRadiusBottom(context)
        }
    }
    return (roundedCornerRadius / density).dp
}

/** 读取厂商提供的底部圆角尺寸。 */
@SuppressLint("DiscouragedApi")
private fun getCornerRadiusBottom(context: Context): Int {
    val resourceId = context.resources.getIdentifier(
        "rounded_corner_radius_bottom",
        "dimen",
        "android",
    )
    return if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId) else 0
}
