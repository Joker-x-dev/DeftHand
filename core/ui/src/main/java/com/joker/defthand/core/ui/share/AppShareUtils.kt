package com.joker.defthand.core.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.foundation.util.`package`.PackageUtils
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用分享工具。
 *
 * 只承载无业务归属的系统分享能力：通过 ACTION_SEND 分享「应用名 + 一句话介绍 + 下载页」，
 * 支持按渠道定向分发到微信、QQ、微博等应用，也支持复制到剪贴板与系统分享面板兜底。
 * 定向渠道不可用时统一回退为复制文案，分享结果通过全局 Snackbar 提示，
 * 调用方无需关心 Android 分享面板与包可见性的差异。
 *
 * @author Joker.X
 */
object AppShareUtils {

    /** 应用下载页地址，对外分享文案中的落地页。 */
    const val DOWNLOAD_PAGE_URL: String = "https://github.com/Joker-x-dev/DeftHand/releases"

    /**
     * 构建应用分享文案。
     *
     * @param context 应用上下文
     * @return 包含应用名、介绍与下载页地址的分享文本
     * @author Joker.X
     */
    fun buildShareText(context: Context): String {
        val appName = PackageUtils.getCurrentAppName(context)
            .ifBlank { context.getString(CoreRes.string.app_name) }
        return context.getString(R.string.me_share_text, appName, DOWNLOAD_PAGE_URL)
    }

    /**
     * 按渠道分发应用分享文案。
     *
     * 定向渠道按候选包名依次尝试启动，短信走 smsto: 协议，复制写入剪贴板，
     * 更多交由系统分享面板处理；定向渠道不可用时复制文案并提示，入口始终给出可用结果。
     *
     * 定向发送不需要额外的包可见性声明，目标不可用时由 startActivity 抛出
     * ActivityNotFoundException，因此以启动结果判定渠道可用性。
     *
     * @param context 应用上下文
     * @param target 分享渠道
     * @return true 表示已交给目标应用或系统面板处理，false 表示已回退为复制文案
     * @author Joker.X
     */
    fun shareToTarget(context: Context, target: AppShareTarget): Boolean {
        val text = buildShareText(context)
        return when (target) {
            AppShareTarget.COPY -> {
                copyText(context, text)
                true
            }
            AppShareTarget.MORE -> {
                shareApp(context)
                true
            }
            AppShareTarget.SMS -> {
                val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("smsto:")
                    putExtra("sms_body", text)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (startActivitySafely(context, smsIntent)) {
                    true
                } else {
                    fallbackCopy(context, text, context.getString(target.labelRes))
                    false
                }
            }
            else -> {
                // 同一渠道可能有多个候选客户端，例如 QQ / TIM、Facebook / Facebook Lite。
                val started = target.packageNames.any { packageName ->
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                        setPackage(packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivitySafely(context, sendIntent)
                }
                if (started) {
                    true
                } else {
                    fallbackCopy(context, text, context.getString(target.labelRes))
                    false
                }
            }
        }
    }

    /**
     * 唤起系统分享面板分享应用。
     *
     * 没有可分享应用或分享面板无法启动时回退为复制文案并提示，分享入口始终给出可用结果。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    fun shareApp(context: Context) {
        val text = buildShareText(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        if (sendIntent.resolveActivity(context.packageManager) == null) {
            copyText(context, text)
            return
        }
        val chooser = Intent
            .createChooser(sendIntent, context.getString(R.string.me_quick_share_app))
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(chooser) }
            .onFailure { copyText(context, text) }
    }

    /**
     * 分享应用文案到指定应用。
     *
     * 通过 ACTION_SEND 定向发送到目标包名，目标未安装或无法处理分享时不抛出异常，
     * 改为复制文案并提示，保证渠道入口始终给出可用结果。
     *
     * 定向发送不需要额外的包可见性声明，目标不可用时由 startActivity 抛出
     * ActivityNotFoundException，因此这里以启动结果判定渠道可用性。
     *
     * @param context 应用上下文
     * @param packageName 目标应用包名
     * @param targetName 目标应用展示名称，用于未安装提示
     * @return true 表示已交给目标应用处理，false 表示已回退为复制文案
     * @author Joker.X
     */
    fun shareToPackage(context: Context, packageName: String, targetName: String): Boolean {
        val text = buildShareText(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(sendIntent) }.isSuccess
        if (started) return true
        // 目标未安装：复制文案并一次性提示结果，避免复制成功与失败各弹一条消息。
        val copied = writeClipboard(context, text)
        AppSnackbar.show(
            if (copied) {
                AppSnackbar.resolveString(R.string.share_target_not_installed, targetName)
            } else {
                context.getString(R.string.me_share_copy_failed)
            },
        )
        return false
    }

    /**
     * 复制应用分享文案到剪贴板并提示。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    fun copyShareText(context: Context) {
        copyText(context, buildShareText(context))
    }

    /**
     * 定向渠道不可用时复制文案并提示。
     *
     * 复制结果与未安装提示合并为一条消息，避免连续弹出两条 Snackbar。
     *
     * @param context 应用上下文
     * @param text 分享文案
     * @param targetName 渠道展示名称
     * @author Joker.X
     */
    private fun fallbackCopy(context: Context, text: String, targetName: String) {
        val copied = writeClipboard(context, text)
        AppSnackbar.show(
            if (copied) {
                AppSnackbar.resolveString(R.string.share_target_not_installed, targetName)
            } else {
                context.getString(R.string.me_share_copy_failed)
            },
        )
    }

    /**
     * 启动系统页面，失败时返回 false 而不抛出异常。
     *
     * @param context 应用上下文
     * @param intent 待启动的意图
     * @return true 表示目标页面已被拉起
     * @author Joker.X
     */
    private fun startActivitySafely(context: Context, intent: Intent): Boolean {
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * 写入剪贴板并按结果提示。
     *
     * @param context 应用上下文
     * @param text 待复制文本
     * @author Joker.X
     */
    private fun copyText(context: Context, text: String) {
        val copied = writeClipboard(context, text)
        AppSnackbar.show(if (copied) R.string.me_share_copied else R.string.me_share_copy_failed)
    }

    /**
     * 静默写入剪贴板。
     *
     * @param context 应用上下文
     * @param text 待复制文本
     * @return true 表示写入成功，false 表示剪贴板不可用
     * @author Joker.X
     */
    private fun writeClipboard(context: Context, text: String): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        return runCatching {
            clipboard?.setPrimaryClip(
                ClipData.newPlainText(context.getString(CoreRes.string.app_name), text),
            )
        }.getOrNull() != null
    }
}
