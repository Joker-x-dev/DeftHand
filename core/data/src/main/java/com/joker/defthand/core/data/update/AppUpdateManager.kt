package com.joker.defthand.core.data.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.data.R
import com.joker.defthand.core.data.repository.UpdateRepository
import com.joker.defthand.core.model.entity.AppVersionInfo
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 应用更新管理器。
 *
 * 负责按当前版本代码查询最新版本、弹出更新提示，并在确认后交给系统下载器下载安装包；
 * 下载完成后拉起系统安装器。强制更新时提示不可取消。
 *
 * @param context 应用上下文
 * @param updateRepository 应用更新仓库
 * @author Joker.X
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val updateRepository: UpdateRepository,
) {

    /** 是否有检查请求在执行，避免启动检查与手动检查并发。 */
    private var checking: Boolean = false

    /** 当前下载任务 ID，-1 表示没有下载任务。 */
    private var pendingDownloadId: Long = -1L

    /** 当前下载的安装包文件。 */
    private var pendingApk: File? = null

    /** 下载完成广播接收器，下载结束后注销。 */
    private var downloadReceiver: BroadcastReceiver? = null

    /**
     * 检查应用更新。
     *
     * @param manual 是否为用户手动触发，手动检查在已是最新或失败时给出提示
     * @author Joker.X
     */
    fun checkForUpdate(manual: Boolean = false) {
        if (checking) return
        checking = true
        appScope.launch {
            try {
                // 网络异常不能冒泡到协程外层，否则检查更新会把整个应用进程带崩。
                val response = runCatching {
                    updateRepository.checkVersion(AppRuntimeContext.currentVersionCode()).first()
                }.getOrNull()
                if (response == null) {
                    if (manual) AppSnackbar.show(R.string.update_check_failed)
                    return@launch
                }
                val info = response.data
                if (!response.isSucceeded || info == null) {
                    if (manual) AppSnackbar.show(R.string.update_check_failed)
                    return@launch
                }
                if (!info.hasNew) {
                    if (manual) AppSnackbar.show(R.string.update_latest)
                    return@launch
                }
                promptUpdate(info)
            } finally {
                checking = false
            }
        }
    }

    /**
     * 弹出更新提示。
     *
     * 强制更新时隐藏取消按钮，并禁止点击遮罩或返回键关闭。
     *
     * @param info 最新版本信息
     * @author Joker.X
     */
    private fun promptUpdate(info: AppVersionInfo) {
        val forceUpdate = info.isForceUpdate
        AppDialogState.confirm(
            title = AppDialogState.resolveString(R.string.update_title, info.version),
            summary = info.description.ifBlank {
                AppDialogState.resolveString(R.string.update_summary_default)
            },
            confirmText = AppDialogState.resolveString(R.string.update_now),
            cancelText = AppDialogState.resolveString(R.string.update_later),
            dismissOnClickOutside = !forceUpdate,
            onConfirm = { startDownload(info) },
            onCancel = if (forceUpdate) null else ({}),
        )
    }

    /**
     * 交给系统下载器下载安装包。
     *
     * 直链为空时回退打开网盘分享页，由浏览器完成下载。
     *
     * @param info 最新版本信息
     * @author Joker.X
     */
    private fun startDownload(info: AppVersionInfo) {
        val downloadUrl = info.url.ifBlank { info.thirdPartyUrl.orEmpty() }
        if (downloadUrl.isBlank()) {
            AppSnackbar.show(R.string.update_download_url_missing)
            return
        }
        if (info.url.isBlank()) {
            // 直链缺失时只能打开分享页，无法保证下载与安装可自动衔接。
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { AppSnackbar.show(R.string.update_open_browser_failed) }
            return
        }

        val fileName = "DeftHand-" + info.version + ".apk"
        val apkFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            fileName,
        )
        val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
            setTitle("DeftHand " + info.version)
            setMimeType(APK_MIME_TYPE)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        }
        val downloadManager = context.getSystemService(DownloadManager::class.java)
        if (downloadManager == null) {
            AppSnackbar.show(R.string.update_download_failed)
            return
        }
        pendingApk = apkFile
        pendingDownloadId = downloadManager.enqueue(request)
        registerDownloadReceiver()
        AppSnackbar.show(R.string.update_downloading)
    }

    /**
     * 注册下载完成广播。
     *
     * @author Joker.X
     */
    private fun registerDownloadReceiver() {
        if (downloadReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (downloadId != pendingDownloadId) return
                unregisterDownloadReceiver()
                val apk = pendingApk
                if (apk == null || !apk.exists()) {
                    AppSnackbar.show(R.string.update_download_failed)
                    return
                }
                installApk(apk)
            }
        }
        downloadReceiver = receiver
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * 注销下载完成广播。
     *
     * @author Joker.X
     */
    private fun unregisterDownloadReceiver() {
        val receiver = downloadReceiver ?: return
        runCatching { context.unregisterReceiver(receiver) }
        downloadReceiver = null
    }

    /**
     * 拉起系统安装器安装 APK。
     *
     * @param apk 已下载的安装包
     * @author Joker.X
     */
    private fun installApk(apk: File) {
        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                context.packageName + FILE_PROVIDER_SUFFIX,
                apk,
            )
        }.getOrNull()
        if (uri == null) {
            AppSnackbar.show(R.string.update_install_failed)
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { AppSnackbar.show(R.string.update_install_failed) }
    }

    private companion object {

        /** 安装包 MIME 类型。 */
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** FileProvider 授权后缀，与清单中的 authorities 保持一致。 */
        const val FILE_PROVIDER_SUFFIX = ".fileprovider"
    }
}
