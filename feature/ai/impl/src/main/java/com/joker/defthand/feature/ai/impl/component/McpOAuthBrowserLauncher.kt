package com.joker.defthand.feature.ai.impl.component

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 打开 OAuth 浏览器授权页。
 *
 * 使用系统外部浏览器承载授权页面，不把授权地址交给应用内 WebView，避免用户凭据经过 WebView 容器。
 * 浏览器缺失或系统拒绝启动时返回可读错误，由调用方展示并保留重试入口。
 *
 * @param context 启动 Intent 的上下文
 * @param url 授权地址
 * @return 打开失败时的说明，成功时为 null
 * @author Joker.X
 */
internal fun openMcpOAuthBrowser(context: Context, url: String): String? = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    null
} catch (_: ActivityNotFoundException) {
    "没有可用的浏览器"
} catch (_: SecurityException) {
    "无法打开浏览器"
}
