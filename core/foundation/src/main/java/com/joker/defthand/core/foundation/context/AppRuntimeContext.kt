package com.joker.defthand.core.foundation.context

import android.app.Application

/**
 * 应用进程级上下文。
 *
 * 特权服务、无障碍服务与各类进程级单例需要跨页面的同一份实时状态，因此不通过
 * Hilt 注入 Application，而是由 [android.app.Application] 启动时初始化一次。
 *
 * @author Joker.X
 */
object AppRuntimeContext {

    /** 应用 Application 实例，初始化前访问会抛出 [UninitializedPropertyAccessException]。 */
    lateinit var application: Application
        private set

    /**
     * 已初始化的 Application；未初始化时返回 null。
     *
     * 供设计期预览等没有 Application 生命周期的场景安全取值，
     * 运行期代码仍应直接使用 [application] 以暴露初始化缺失。
     *
     * @return Application 实例，未初始化时为 null
     * @author Joker.X
     */
    val applicationOrNull: Application?
        get() = if (::application.isInitialized) application else null

    /**
     * 初始化进程级上下文。
     *
     * @param application 应用 Application 实例
     * @author Joker.X
     */
    fun initialize(application: Application) {
        this.application = application
    }

    /**
     * 读取当前应用版本号。
     *
     * 库模块无法通过 BuildConfig 获取应用版本，统一在运行时从包管理器读取。
     *
     * @return 当前版本号，读取失败时为 0
     * @author Joker.X
     */
    fun currentVersionCode(): Int = runCatching {
        val info = application.packageManager.getPackageInfo(application.packageName, 0)
        info.longVersionCode.toInt()
    }.getOrDefault(0)

    /**
     * 读取当前应用版本名。
     *
     * 库模块无法通过 BuildConfig 获取应用版本，统一在运行时从包管理器读取。
     *
     * @return 当前版本名，读取失败时为空字符串
     * @author Joker.X
     */
    fun currentVersionName(): String = runCatching {
        application.packageManager.getPackageInfo(application.packageName, 0).versionName ?: ""
    }.getOrDefault("")
}