package com.joker.defthand.core.automation.display

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import androidx.annotation.Keep
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 虚拟屏承载服务。
 *
 * 由特权层以 shell 身份拉起：建一块对外可见的虚拟屏、把目标应用启动到该屏、
 * 并向该屏注入触摸与按键。这三项能力都需要普通应用无法获得的系统权限，
 * 因此全部在特权进程内完成，应用侧只经 [IDisplayHost] 调用。
 *
 * 刻意使用无参构造函数：特权层拉起用户服务时不会下发上下文配置，带 Context 参数的构造函数
 * 会导致实例化直接失败。上下文在首次调用时按调用方包名自行创建。
 *
 * @author Joker.X
 */
@Keep
class DisplayHostService : IDisplayHost.Stub() {

    /** 已创建的虚拟屏，键为屏号。 */
    private val displays = ConcurrentHashMap<Int, VirtualDisplay>()


    /** 惰性创建的包上下文。 */
    @Volatile
    private var packageContext: Context? = null

    /** 上下文创建锁。 */
    private val contextLock = Any()

    /** 各屏的保活任务，键为屏号。 */
    private val keepAwake = ConcurrentHashMap<Int, Runnable>()

    /** 主线程任务投递器，用于启动后的窗口模式校正。 */
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun createDisplay(
        surface: Surface,
        width: Int,
        height: Int,
        dpi: Int,
        packageName: String,
    ): Int {
        if (width <= 0 || height <= 0 || dpi <= 0) {
            Log.w(TAG, "createDisplay 尺寸非法：${width}x${height}@${dpi}")
            return -1
        }
        val context = context(packageName)
        if (context == null) {
            Log.e(TAG, "createDisplay 无法创建上下文，package=$packageName")
            return -1
        }
        return try {
            create(context, surface, width, height, dpi, trusted = true)
        } catch (error: SecurityException) {
            // 有的系统不给 shell 分配可信屏，去掉只对可信屏可用的标志再建一次。
            Log.w(TAG, "可信屏被拒绝，降级重试", error)
            runCatching { create(context, surface, width, height, dpi, trusted = false) }
                .onFailure { Log.e(TAG, "createDisplay 降级仍失败", it) }
                .getOrDefault(-1)
        } catch (error: Throwable) {
            Log.e(TAG, "createDisplay 失败", error)
            -1
        }
    }

    override fun releaseDisplay(displayId: Int) {
        stopKeepAwake(displayId)
        displays.remove(displayId)?.let { runCatching { it.release() } }
    }

    override fun startApp(displayId: Int, packageName: String): Int {
        if (!displays.containsKey(displayId)) {
            Log.w(TAG, "startApp 屏不存在：$displayId")
            return START_NO_LAUNCHER
        }
        val context = packageContext
        if (context == null) {
            Log.e(TAG, "startApp 上下文尚未创建")
            return START_FAILED
        }
        // 启动前再确认一次全屏窗口模式，避免屏幕被系统重新成组后回到自由窗口。
        setFullscreenWindowingMode(displayId)
        // 冷启动目标应用：已存在的进程会沿用它在主屏时的窗口配置，界面按旧配置排版并偏移。
        forceStop(packageName)
        val launch = runCatching { context.packageManager.getLaunchIntentForPackage(packageName) }
            .getOrNull()
        if (launch == null) {
            Log.w(TAG, "startApp 没有可启动入口：$packageName")
            return START_NOT_INSTALLED
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = runCatching {
            ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()
        }.getOrNull()
        // 以 shell 包名调用活动任务服务：包名与调用 uid 对得上，系统才按指定屏启动。
        if (startViaTaskManager(displayId, launch, options)) {
            mainHandler.postDelayed({ lockRotation(displayId) }, ROTATION_SYNC_DELAY_MILLIS)
            Log.d(TAG, "startApp 成功：$packageName -> display $displayId")
            return START_OK
        }
        return if (amStart(displayId, launch, packageName)) START_OK else START_FAILED
    }

    override fun injectStroke(
        displayId: Int,
        xs: IntArray,
        ys: IntArray,
        times: LongArray,
    ): Boolean {
        val context = packageContext ?: return false
        if (!displays.containsKey(displayId)) return false
        val count = xs.size
        if (count < 2 || ys.size != count || times.size != count) return false
        if (times[0] != 0L) return false
        val downAt = SystemClock.uptimeMillis()
        var success = true
        for (index in 0 until count) {
            val target = downAt + times[index]
            val wait = target - SystemClock.uptimeMillis()
            if (wait > 0) SystemClock.sleep(wait)
            val action = when (index) {
                0 -> MotionEvent.ACTION_DOWN
                count - 1 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val event = MotionEvent.obtain(
                downAt,
                target,
                action,
                xs[index].toFloat(),
                ys[index].toFloat(),
                1f,
                1f,
                0,
                1f,
                1f,
                0,
                0,
            )
            val injected = try {
                motionSetDisplay.invoke(event, displayId)
                inject(context, event, INJECT_MODE_ASYNC)
            } finally {
                event.recycle()
            }
            success = success && injected
        }
        return success
    }

    override fun injectKey(displayId: Int, keyCode: Int, metaState: Int): Boolean {
        val context = packageContext ?: return false
        if (!displays.containsKey(displayId)) return false
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState)
        val downOk = injectKeyEvent(context, down, displayId)
        val upOk = injectKeyEvent(context, up, displayId)
        return downOk && upOk
    }

    override fun releaseAll() {
        displays.values.forEach { runCatching { it.release() } }
        displays.clear()
        Log.d(TAG, "releaseAll 完成")
    }

    /**
     * 创建并缓存包上下文。
     *
     * 优先复用已存在的 ActivityThread，没有则在当前线程创建主 Looper 后再取系统上下文；
     * 系统上下文只用于建屏与输入注入，读取启动入口需要包上下文。
     *
     * @param packageName 调用方包名
     * @return 包上下文，创建失败时为 null
     * @author Joker.X
     */
    private fun context(packageName: String): Context? {
        packageContext?.let { return it }
        synchronized(contextLock) {
            packageContext?.let { return it }
            // 调用来自 binder 线程，本线程没有 Looper，ActivityThread 无法就地创建；
            // 改在一条自带 Looper 的独立线程上创建，并把结果缓存下来复用。
            val holder = arrayOfNulls<Context>(1)
            val latch = CountDownLatch(1)
            val thread = Thread({
                try {
                    android.os.Looper.prepare()
                    val type = Class.forName("android.app.ActivityThread")
                    val activityThread = type.getMethod("systemMain").invoke(null)
                    val systemContext = type.getMethod("getSystemContext")
                        .invoke(activityThread) as Context
                    // 系统要求建屏时的包名与调用方 uid 对应，因此按本进程 uid 取属主包名，
                    // 不能直接使用应用包名（用户服务通常以 shell 身份运行）。
                    val ownerPackage = runCatching {
                        systemContext.packageManager.getPackagesForUid(android.os.Process.myUid())
                            ?.firstOrNull()
                    }.getOrNull().orEmpty().ifBlank { packageName }
                    Log.d(TAG, "建屏属主包名：$ownerPackage（uid=${android.os.Process.myUid()}）")
                    holder[0] = runCatching {
                        systemContext.createPackageContext(
                            ownerPackage,
                            Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY,
                        )
                    }.onFailure { Log.w(TAG, "createPackageContext 失败，退回系统上下文", it) }
                        .getOrDefault(systemContext)
                    latch.countDown()
                    // 保持线程存活，使 ActivityThread 的主 Handler 持续可用。
                    android.os.Looper.loop()
                } catch (error: Throwable) {
                    Log.e(TAG, "创建上下文线程失败", error)
                    latch.countDown()
                }
            }, "defthand-display-context").apply { isDaemon = true }
            thread.start()
            latch.await(CONTEXT_WAIT_SECONDS, TimeUnit.SECONDS)
            val resolved = holder[0]
            if (resolved == null) {
                Log.e(TAG, "无法取得系统上下文")
                return null
            }
            packageContext = resolved
            Log.d(TAG, "上下文就绪：${resolved.packageName}")
            return resolved
        }
    }

    /**
     * 读取当前 ActivityThread。
     *
     * @return ActivityThread 实例，尚未初始化时为 null
     * @author Joker.X
     */
    private fun currentActivityThread(): Any? = runCatching {
        Class.forName("android.app.ActivityThread")
            .getMethod("currentActivityThread")
            .invoke(null)
    }.getOrNull()

    /**
     * 创建虚拟屏并登记屏号。
     *
     * @param context 包上下文
     * @param surface 画面输出目标
     * @param width 逻辑宽度
     * @param height 逻辑高度
     * @param dpi 屏幕密度
     * @param trusted 是否按可信屏创建
     * @return 屏号，失败返回 -1
     * @author Joker.X
     */
    private fun create(
        context: Context,
        surface: Surface,
        width: Int,
        height: Int,
        dpi: Int,
        trusted: Boolean,
    ): Int {
        val manager = context.getSystemService(DisplayManager::class.java)
            ?: throw IllegalStateException("无法获取显示服务")
        val display = manager.createVirtualDisplay(
            DISPLAY_NAME,
            width,
            height,
            dpi,
            surface,
            displayFlags(trusted),
        )
        val id = display.display.displayId
        displays[id] = display
        setFullscreenWindowingMode(id)
        lockRotation(id)
        startKeepAwake(id)
        Log.d(TAG, "createDisplay 成功：display $id，trusted=$trusted")
        return id
    }

    /**
     * 让虚拟屏保持亮屏。
     *
     * 自带显示组的虚拟屏有独立的息屏计时，注入的输入不算用户操作；一旦睡过去画面就不再合成，
     * 截图停在旧帧、点按也没有反应。这里按周期替它上报一次用户操作。
     *
     * @param displayId 目标屏号
     * @author Joker.X
     */
    private fun startKeepAwake(displayId: Int) {
        val method = runCatching {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "power")
            val power = Class.forName("android.os.IPowerManager\$Stub")
                .getMethod("asInterface", android.os.IBinder::class.java)
                .invoke(null, binder)
            power?.javaClass?.methods?.firstOrNull {
                it.name == "userActivity" && it.parameterTypes.size == 4
            }?.let { power to it }
        }.getOrNull() ?: return
        val (power, userActivity) = method
        val task = object : Runnable {
            override fun run() {
                if (!displays.containsKey(displayId)) return
                runCatching {
                    userActivity.invoke(
                        power,
                        displayId,
                        SystemClock.uptimeMillis(),
                        USER_ACTIVITY_EVENT_TOUCH,
                        0,
                    )
                }.onFailure { Log.w(TAG, "保活上报失败：display=$displayId", it) }
                mainHandler.postDelayed(this, KEEP_AWAKE_INTERVAL_MILLIS)
            }
        }
        keepAwake[displayId] = task
        mainHandler.post(task)
    }

    /**
     * 停止虚拟屏的保活上报。
     *
     * @param displayId 目标屏号
     * @author Joker.X
     */
    private fun stopKeepAwake(displayId: Int) {
        keepAwake.remove(displayId)?.let { mainHandler.removeCallbacks(it) }
    }

    /**
     * 锁定虚拟屏的显示方向。
     *
     * 应用启动后会按自身朝向请求旋转显示，横向坐标随之偏移，画面被挤出可视区；
     * 锁定方向后布局保持稳定，画面始终铺满。
     *
     * @param displayId 目标屏号
     * @author Joker.X
     */
    private fun lockRotation(displayId: Int) {
        val byService = runCatching {
            val windowManager = Class.forName("android.view.WindowManagerGlobal")
                .getMethod("getWindowManagerService")
                .invoke(null)
            val method = windowManager?.javaClass?.methods?.first { it.name == "freezeDisplayRotation" }
            if (method != null && windowManager != null) {
                if (method.parameterTypes.size == 3) {
                    method.invoke(windowManager, displayId, Surface.ROTATION_0, LOCKED_ROTATION_TAG)
                } else {
                    method.invoke(windowManager, displayId, Surface.ROTATION_0)
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (byService) return
        runCatching {
            ProcessBuilder(
                WM_COMMAND,
                "user-rotation",
                "-d",
                displayId.toString(),
                "lock",
                Surface.ROTATION_0.toString(),
            ).redirectErrorStream(true).start().waitFor()
        }.onFailure { Log.w(TAG, "锁定屏方向失败：display=$displayId", it) }
    }

    /**
     * 把虚拟屏的窗口模式设为全屏。
     *
     * 不设置时，部分系统会把副屏上的应用放进自由窗口，画面只占屏幕一角；
     * 设为全屏后应用按整屏排版，画面才能铺满。
     *
     * @param displayId 目标屏号
     * @author Joker.X
     */
    private fun setFullscreenWindowingMode(displayId: Int) {
        val byService = runCatching {
            val windowManager = Class.forName("android.view.WindowManagerGlobal")
                .getMethod("getWindowManagerService")
                .invoke(null)
            windowManager?.javaClass
                ?.getMethod(
                    "setWindowingMode",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                )
                ?.invoke(windowManager, displayId, WINDOWING_MODE_FULLSCREEN)
            true
        }.getOrDefault(false)
        if (byService) return
        val exit = runCatching {
            ProcessBuilder(
                WM_COMMAND,
                "set-display-windowing-mode",
                "-d",
                displayId.toString(),
                WINDOWING_MODE_FULLSCREEN.toString(),
            ).redirectErrorStream(true).start().waitFor()
        }.getOrElse { -1 }
        if (exit != 0) Log.w(TAG, "设置全屏窗口模式失败：display=$displayId exit=$exit")
    }

    /**
     * 注入单个输入事件。
     *
     * @param context 包上下文
     * @param event 输入事件
     * @param mode 注入模式
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun inject(context: Context, event: InputEvent, mode: Int): Boolean = runCatching {
        val manager = context.getSystemService(Context.INPUT_SERVICE)
            ?: return false
        val method = manager.javaClass
            .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
        method.invoke(manager, event, mode) as Boolean
    }.onFailure { Log.w(TAG, "输入注入失败", it) }.getOrDefault(false)

    /**
     * 注入一次按键。
     *
     * @param context 包上下文
     * @param event 按键事件
     * @param displayId 目标屏号
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun injectKeyEvent(context: Context, event: KeyEvent, displayId: Int): Boolean =
        runCatching {
            keySetDisplay.invoke(event, displayId)
            inject(context, event, INJECT_MODE_WAIT_FOR_RESULT)
        }.getOrDefault(false)

    /**
     * 结束目标应用的所有进程。
     *
     * 应用若已在别的屏上运行，直接拉到虚拟屏会沿用原来的窗口配置，界面按旧配置排版；
     * 先结束进程再启动，它才会按虚拟屏的配置重新测量布局。
     *
     * @param packageName 目标应用包名
     * @author Joker.X
     */
    private fun forceStop(packageName: String) {
        val exit = runCatching {
            ProcessBuilder(AM_COMMAND, "force-stop", packageName)
                .redirectErrorStream(true)
                .start()
                .waitFor()
        }.getOrElse { -1 }
        if (exit != 0) Log.w(TAG, "结束应用进程失败：package=$packageName exit=$exit")
    }

    /**
     * 通过活动任务服务在指定屏上启动应用。
     *
     * 以 shell 包名作为调用方，与特权进程的 uid 一致；启动后由系统的显示策略决定窗口模式，
     * 副屏上就是全屏，不会落到自由窗口里。
     *
     * @param displayId 目标屏号
     * @param intent 启动意图
     * @param options 启动参数，含目标屏号
     * @return 启动成功时为 true
     * @author Joker.X
     */
    private fun startViaTaskManager(displayId: Int, intent: Intent, options: android.os.Bundle?): Boolean =
        runCatching {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "activity_task")
            val taskManager = Class.forName("android.app.IActivityTaskManager\$Stub")
                .getMethod("asInterface", android.os.IBinder::class.java)
                .invoke(null, binder)
            val start = taskManager.javaClass.methods.first {
                it.name == "startActivityAsUser" && it.parameterTypes.size == 12
            }
            // (caller, callingPackage, callingFeatureId, intent, resolvedType, resultTo, resultWho,
            //  requestCode, flags, profilerInfo, options, userId)
            val result = start.invoke(
                taskManager,
                null,
                SHELL_PACKAGE,
                null,
                intent,
                null,
                null,
                null,
                0,
                0,
                null,
                options,
                USER_CURRENT,
            ) as Int
            Log.d(TAG, "startActivityAsUser 返回 $result，display=$displayId")
            result >= 0
        }.onFailure { Log.w(TAG, "startActivityAsUser 不可用，改用 am start", it) }
            .getOrDefault(false)

    /**
     * 以 shell 命令启动应用。
     *
     * 反射启动被系统拒绝时的兜底：命令与特权进程同为 shell 身份，
     * 行为与手工执行一致，只是多一次进程创建开销。
     *
     * @param displayId 目标屏号
     * @param intent 已解析启动意图
     * @param packageName 目标应用包名，供动作与组件缺失时使用
     * @return 启动成功时为 true
     * @author Joker.X
     */
    private fun amStart(displayId: Int, intent: Intent, packageName: String): Boolean {
        val component = intent.component
        val base = listOf("am", "start", "--display", displayId.toString())
        val arguments = if (component != null) {
            base + listOf("-n", component.flattenToShortString())
        } else {
            base + listOf("-p", packageName)
        }
        return runCatching {
            Log.d(TAG, "执行 ${arguments.joinToString(" ")}")
            ProcessBuilder(arguments).redirectErrorStream(true).start().waitFor() == 0
        }.getOrDefault(false)
    }

    private companion object {

        /** 日志标签。 */
        const val TAG = "DisplayHost"

        /** 虚拟屏名称，便于在系统 dump 中识别。 */
        const val DISPLAY_NAME = "defthand-pip"


        /** 保活上报的间隔（毫秒）。 */
        const val KEEP_AWAKE_INTERVAL_MILLIS = 4000L

        /** 用户操作事件：触摸。 */
        const val USER_ACTIVITY_EVENT_TOUCH = 2

        /** shell 包名，特权进程以该包名调用系统服务。 */
        const val SHELL_PACKAGE = "com.android.shell"

        /** 当前用户标识，交由系统解析。 */
        const val USER_CURRENT = -2

        /** 窗口模式：全屏。 */
        const val WINDOWING_MODE_FULLSCREEN = 1

        /** 系统窗口管理命令的绝对路径，特权进程的 PATH 可能不含系统目录。 */
        const val WM_COMMAND = "/system/bin/wm"

        /** 系统活动管理命令的绝对路径。 */
        const val AM_COMMAND = "/system/bin/am"

        /** 启动后校正屏方向的延迟（毫秒），等待任务建立完成。 */
        const val ROTATION_SYNC_DELAY_MILLIS = 800L




        /** 锁定屏方向时写入的调用方标记。 */
        const val LOCKED_ROTATION_TAG = "defthand"

        /** 等待上下文线程就绪的秒数。 */
        const val CONTEXT_WAIT_SECONDS = 5L

        /** 启动成功。 */
        const val START_OK = 0

        /** 目标屏已被释放。 */
        const val START_NO_LAUNCHER = 1

        /** 应用没有可启动入口。 */
        const val START_NOT_INSTALLED = 2

        /** 启动失败。 */
        const val START_FAILED = 3

        /** 输入注入：异步投递。 */
        const val INJECT_MODE_ASYNC = 0

        /** 输入注入：等待系统决定投给谁。 */
        const val INJECT_MODE_WAIT_FOR_RESULT = 1

        /** 虚拟屏标志：对外可见。 */
        const val FLAG_PUBLIC = 1 shl 0

        /** 虚拟屏标志：只显示自己的内容。 */
        const val FLAG_OWN_CONTENT_ONLY = 1 shl 3

        /** 虚拟屏标志：支持触摸。 */
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6

        /** 虚拟屏标志：跟随内容旋转。 */
        const val FLAG_ROTATES_WITH_CONTENT = 1 shl 7

        /** 虚拟屏标志：移除时销毁其上内容。 */
        const val FLAG_DESTROY_CONTENT_ON_REMOVAL = 1 shl 8

        /** 虚拟屏标志：可信屏。 */
        const val FLAG_TRUSTED = 1 shl 10

        /** 虚拟屏标志：自成一显示组。 */
        const val FLAG_OWN_DISPLAY_GROUP = 1 shl 11

        /** 虚拟屏标志：常亮解锁。 */
        const val FLAG_ALWAYS_UNLOCKED = 1 shl 12

        /** 虚拟屏标志：关闭触摸反馈。 */
        const val FLAG_TOUCH_FEEDBACK_DISABLED = 1 shl 13

        /** 虚拟屏标志：可持有焦点。 */
        const val FLAG_OWN_FOCUS = 1 shl 14

        /** 虚拟屏标志：不抢夺主屏最上层焦点。 */
        const val FLAG_STEAL_TOP_FOCUS_DISABLED = 1 shl 16

        /** 触摸事件设置目标屏的方法。 */
        val motionSetDisplay by lazy {
            MotionEvent::class.java
                .getMethod("setDisplayId", Int::class.javaPrimitiveType)
                .apply { isAccessible = true }
        }

        /** 按键事件设置目标屏的方法。 */
        val keySetDisplay by lazy {
            KeyEvent::class.java
                .getMethod("setDisplayId", Int::class.javaPrimitiveType)
                .apply { isAccessible = true }
        }

        /**
         * 建屏标志。
         *
         * 依赖可信屏的几项只在系统确认 shell 拥有可信屏权限时附加：附加后虚拟屏自成显示组、
         * 常亮，并显式声明「可持有焦点但不抢夺主屏最上层焦点」。缺少后两项时，虚拟屏会被系统
         * 当成最上层焦点屏，主屏回到桌面会把桌面任务搬进虚拟屏，顶掉正在执行的界面。
         *
         * @param trusted 是否按可信屏创建
         * @return 标志位组合
         * @author Joker.X
         */
        fun displayFlags(trusted: Boolean): Int {
            var flags = FLAG_PUBLIC or FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH or
                FLAG_ROTATES_WITH_CONTENT or FLAG_DESTROY_CONTENT_ON_REMOVAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                flags = flags or FLAG_TOUCH_FEEDBACK_DISABLED
                if (trusted) {
                    flags = flags or FLAG_TRUSTED or FLAG_OWN_DISPLAY_GROUP or FLAG_ALWAYS_UNLOCKED
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && trusted) {
                flags = flags or FLAG_OWN_FOCUS or FLAG_STEAL_TOP_FOCUS_DISABLED
            }
            return flags
        }
    }
}
