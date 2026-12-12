package com.joker.defthand.core.automation.display

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.KeyEvent

/**
 * 虚拟屏承载服务的命令行自检入口。
 *
 * 以 shell 身份直接实例化 [DisplayHostService]，验证建屏、跨屏启动、收帧与注入四步；
 * 该身份与特权层拉起用户服务后的运行环境一致，因此可在没有 Shizuku 的模拟器上
 * 单独验证服务端代码，排除「绑定通道」这一层干扰。
 *
 * 运行方式：
 * ```
 * adb shell CLASSPATH=<apk 路径> app_process /system/bin \
 *   com.joker.defthand.core.automation.display.DisplayHostCli <包名> [目标应用包名]
 * ```
 *
 * @author Joker.X
 */
object DisplayHostCli {

    /** 等待画面帧的时长（毫秒）。 */
    private const val FRAME_WAIT_MILLIS = 3_000L

    /**
     * 命令行入口。
     *
     * @param args 第一个参数为本应用包名，第二个参数为要启动的目标应用包名
     * @author Joker.X
     */
    @JvmStatic
    fun main(args: Array<String>) {
        val packageName = args.getOrNull(0) ?: "com.joker.defthand.debug"
        val target = args.getOrNull(1) ?: "com.android.settings"
        println("[CLI] 起始 uid=${android.os.Process.myUid()} package=$packageName target=$target")
        val metrics = realMetrics(packageName)
        println("[CLI] 主屏尺寸=${metrics.widthPixels}x${metrics.heightPixels}@${metrics.densityDpi}")
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
            println("[CLI] 无法读取主屏尺寸，终止")
            return
        }
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val thread = HandlerThread("cli-frames").apply { start() }
        val handler = Handler(thread.looper)
        var frames = 0
        val service = DisplayHostService()
        reader.setOnImageAvailableListener({ source ->
            val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            frames++
            image.close()
        }, handler)
        val displayId = service.createDisplay(reader.surface, width, height, metrics.densityDpi, packageName)
        println("[CLI] createDisplay -> $displayId")
        if (displayId == -1) {
            println("[CLI] 建屏失败，终止")
            runCatching { reader.close() }
            thread.quitSafely()
            System.exit(1)
        }
        val startCode = service.startApp(displayId, target)
        println("[CLI] startApp -> $startCode")
        val deadline = SystemClock.uptimeMillis() + FRAME_WAIT_MILLIS
        while (SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100L)
        println("[CLI] 收到帧数=$frames")
        val tapOk = service.injectStroke(
            displayId,
            intArrayOf(width / 2, width / 2),
            intArrayOf(height / 2, height / 2),
            longArrayOf(0L, 60L),
        )
        println("[CLI] injectStroke -> $tapOk")
        val backOk = service.injectKey(displayId, KeyEvent.KEYCODE_BACK, 0)
        println("[CLI] injectKey -> $backOk")
        service.releaseAll()
        runCatching { reader.close() }
        thread.quitSafely()
        println("[CLI] 结束")
        // 帧线程与系统服务可能持有非守护线程，显式退出避免命令行挂起。
        System.exit(0)
    }

    /**
     * 读取主屏真实尺寸。
     *
     * @param packageName 用于构建上下文的应用包名
     * @return 主屏显示参数
     * @author Joker.X
     */
    private fun realMetrics(packageName: String): DisplayMetrics {
        val metrics = DisplayMetrics()
        val current = runCatching {
            Class.forName("android.app.ActivityThread").getMethod("currentActivityThread").invoke(null)
        }.onFailure { println("[CLI] currentActivityThread 失败：${it.message}") }.getOrNull()
        println("[CLI] currentActivityThread=$current")
        val activityThread = current ?: runCatching {
            // systemMain 内部会创建 Handler，当前线程尚未准备 Looper 时会直接抛异常。
            if (android.os.Looper.getMainLooper() == null) {
                android.os.Looper.prepareMainLooper()
                println("[CLI] 已准备主 Looper")
            }
            Class.forName("android.app.ActivityThread").getMethod("systemMain").invoke(null)
        }.onFailure { error ->
            var cause: Throwable? = error
            while (cause != null) {
                println("[CLI] systemMain 失败链：${cause.javaClass.name}: ${cause.message}")
                cause = cause.cause
            }
        }.getOrNull()
        println("[CLI] activityThread=$activityThread")
        val systemContext = activityThread?.let {
            runCatching { it.javaClass.getMethod("getSystemContext").invoke(it) as android.content.Context }
                .onFailure { error -> println("[CLI] getSystemContext 失败：${error.message}") }
                .getOrNull()
        }
        println("[CLI] systemContext=$systemContext")
        val context = systemContext?.let {
            runCatching {
                it.createPackageContext(
                    packageName,
                    android.content.Context.CONTEXT_INCLUDE_CODE or android.content.Context.CONTEXT_IGNORE_SECURITY,
                )
            }.getOrDefault(it)
        }
        context?.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.getRealMetrics(metrics)
        return metrics
    }
}
