package com.joker.defthand.core.automation.privilege

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.IAccessibilityServiceClient
import android.app.ActivityManager
import android.app.ITaskStackListener
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.IBinder
import com.joker.defthand.core.model.common.DeviceUser
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import priv.kit.core.PrivilegeServerInfo

/**
 * 特权服务上下文。
 *
 * 特权服务连接成功后由本对象统一暴露所有特权能力：系统服务读取、输入注入、
 * UiAutomation 注册。连接本身不改变应用权限。应用的其他部分只依赖本对象，
 * 不感知 Root、ADB 或 Shizuku 的差异。
 *
 * @param serverInfo 特权服务的连接信息
 * @author Joker.X
 */
class PrivilegeContext private constructor(
    val serverInfo: PrivilegeServerInfo,
) : PrivilegeInputInjector {

    /** 当前连接实例的启动方式，外部接入的实例保持未知。 */
    @Volatile
    internal var transport: PrivilegeTransport = PrivilegeTransport.UNKNOWN

    /** 仅保留当前服务最近一次宏触摸提交结果，不记录操作内容。 */
    private val touchSubmission = MutableStateFlow<Boolean?>(null)

    /** 当前连接尚未提交触摸时结果为空。 */
    val lastTouchSubmission = touchSubmission.asStateFlow()

    /**
     * 记录输入通道的返回结果，服务实例更换后旧结果随连接释放。
     * @param accepted 输入通道是否接受了完整手势
     */
    fun reportTouchSubmission(accepted: Boolean) {
        touchSubmission.value = accepted
    }

    /** 特权服务生命周期 Binder，随服务进程死亡而失效。 */
    val serverLifecycleBinder = serverInfo.lifecycleBinder

    private val packageManager = CompatPackageManager()
    private val userManager = CompatUserManager()
    private val activityManager = CompatActivityManager()
    private val inputManager = CompatInputManager()
    private val a11yManager = CompatAccessibilityManager()
    private val wmManager = CompatWindowManager()

    /** 已注册的任务栈监听，随上下文释放一并注销。 */
    private var taskStackListener: ITaskStackListener? = null

    /**
     * 注册任务栈监听。
     *
     * 监听实现由调用方提供，特权层只负责挂载与随上下文释放注销。
     *
     * @param listener 任务栈监听
     * @return 是否首次挂载该监听
     * @author Joker.X
     */
    fun registerTaskStackListener(listener: ITaskStackListener): Boolean {
        if (taskStackListener === listener) return false
        activityManager.value.registerTaskStackListener(listener)
        taskStackListener = listener
        return true
    }

    /**
     * 断开特权服务。
     *
     * @author Joker.X
     */
    suspend fun destroy() = unregisterTaskStackListener()

    /** 注销任务栈监听，保留录制与 AI 共用的特权连接。 */
    fun unregisterTaskStackListener() {
        val listener = taskStackListener ?: return
        taskStackListener = null
        runCatching {
            activityManager.value.unregisterTaskStackListener(listener)
        }.onFailure { AppLogger.d("注销任务栈监听失败", it) }
    }

    /**
     * 启动前台服务。
     *
     * 被启动的服务必须声明 `android:exported="true"`。
     *
     * @param intent 目标服务
     * @author Joker.X
     */
    fun startForegroundService(intent: Intent) {
        activityManager.startService(
            intent = intent,
            requireForeground = true,
            callingPackage = "com.android.shell",
            callingFeatureId = null,
        )
    }

    /**
     * 读取任务栈顶任务。
     *
     * @return 顶层任务，无任务时返回 null
     * @author Joker.X
     */
    fun topTask(): ActivityManager.RunningTaskInfo? = activityManager.getTasks().firstOrNull()

    /**
     * 读取当前顶层组件。
     *
     * @return 顶层组件，读取失败时返回 null
     * @author Joker.X
     */
    fun topCpn(): ComponentName? = runCatching { topTask()?.topActivity }.getOrNull()

    /**
     * 读取设备上的用户列表。
     *
     * @param excludeDying 是否排除正在销毁的用户
     * @return 用户列表
     * @author Joker.X
     */
    fun getUsers(excludeDying: Boolean = true): List<DeviceUser> = userManager.getUsers(excludeDying)

    /**
     * 读取指定用户下安装的应用。
     *
     * @param flags 查询标志
     * @param userId 目标用户
     * @return 包信息列表
     * @author Joker.X
     */
    fun getInstalledPackagesAsUser(
        flags: Int,
        userId: Int = currentUserId,
    ): List<PackageInfo> = packageManager.appPackageManager.getInstalledPackagesAsUser(flags, userId)

    override fun tap(x: Float, y: Float, duration: Long): Boolean = inputManager.tap(x, y, duration)

    override fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        duration: Long,
    ): Boolean = inputManager.swipe(startX, startY, endX, endY, duration)

    override fun keyevent(keyCode: Int): Boolean = inputManager.keyevent(keyCode)

    /**
     * 注册 UiAutomation 服务。
     *
     * @param owner 生命周期 Binder
     * @param client 无障碍事件客户端
     * @param info 服务信息
     * @param userId 目标用户
     * @param flags 连接标志
     * @author Joker.X
     */
    fun registerUiTestAutomationService(
        owner: IBinder,
        client: IAccessibilityServiceClient,
        info: AccessibilityServiceInfo,
        userId: Int,
        flags: Int,
    ) {
        a11yManager.registerUiTestAutomationService(owner, client, info, userId, flags)
    }

    /**
     * 注销 UiAutomation 服务。
     *
     * @param client 无障碍事件客户端
     * @author Joker.X
     */
    fun unregisterUiTestAutomationService(client: IAccessibilityServiceClient) {
        a11yManager.unregisterUiTestAutomationService(client)
    }

    /**
     * 判断 UiAutomation 是否被占用。
     *
     * @return 被占用时返回 true
     * @author Joker.X
     */
    fun isUiAutomationRunning(): Boolean = a11yManager.isUiAutomationRunning()

    /** 当前是否已冻结旋转。 */
    fun isRotationFrozen(): Boolean = wmManager.isRotationFrozen

    /** 默认屏幕当前旋转方向。 */
    fun getDefaultDisplayRotation(): Int = wmManager.defaultDisplayRotation

    /**
     * 冻结旋转。
     *
     * @param rotation 目标旋转方向
     * @param caller 调用方标识
     * @author Joker.X
     */
    fun freezeRotation(rotation: Int, caller: String) = wmManager.freezeRotation(rotation, caller)

    /**
     * 解冻旋转。
     *
     * @param caller 调用方标识
     * @author Joker.X
     */
    fun thawRotation(caller: String) = wmManager.thawRotation(caller)

    companion object {
        /**
         * 创建特权上下文，系统授权由各功能独立申请。
         *
         * @param serverInfo 特权服务的连接信息
         * @return 特权上下文
         * @author Joker.X
         */
        fun create(serverInfo: PrivilegeServerInfo): PrivilegeContext = PrivilegeContext(serverInfo)
    }
}
