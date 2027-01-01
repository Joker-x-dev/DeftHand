package com.joker.defthand.core.accessibility

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.data.repository.A11yStoreRepository
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/**
 * 无障碍服务开关控制。
 *
 * 关闭无障碍只需服务自行停用；开启无障碍属于系统设置，普通应用无法直接修改，
 * 只有在持有「写入安全设置」权限（由 ADB 或特权服务授予）时才能程序化开启，
 * 否则需要引导用户到系统无障碍设置中手动开启。
 *
 * 服务组件由业务域通过 [A11yPresence.register] 注册，本对象不依赖具体服务实现。
 * 「用户希望无障碍常驻」的意图经 [A11yStoreRepository] 持久化，本对象不直接操作存储。
 *
 * @author Joker.X
 */
object A11yServiceController {


    /** 写入服务列表后等待系统拉起服务的时间。 */
    private const val START_WAIT_MILLIS = 8000L

    /** 启动冷却窗口，窗口内不重复写入安全设置，避免连续拉起把正在连接的实例杀掉重建。 */
    private const val START_COOLDOWN_MILLIS = 10_000L

    /** 应用安装更新后等待系统完成强停清理的时间，避免恢复写入与系统移除服务竞态。 */
    private const val UPDATE_SETTLE_MILLIS = 10_000L

    /** 进程启动后等待系统处理上一次强停清理的时间。 */
    private const val PROCESS_START_SETTLE_MILLIS = 3_000L

    /** 启动互斥，并发调用串行化，不会交错执行移除与添加。 */
    private val startMutex = Mutex()

    /** 最近一次写入服务列表的时间。 */
    private var lastStartAttemptAt = 0L

    /** 进程启动时刻，用于计算启动静默期。 */
    private val processStartElapsedMillis: Long by lazy { Process.getStartElapsedRealtime() }

    private const val ENABLED_ACCESSIBILITY_SERVICES_SEPARATOR = ':'

    /** 无障碍用户意图仓库，由 Application 启动时绑定。 */
    private lateinit var a11yStoreRepository: A11yStoreRepository

    /**
     * 绑定无障碍用户意图仓库。
     *
     * 无障碍服务由系统创建、无法通过 Hilt 注入，因此由应用入口统一绑定，
     * 后续所有意图读写都经本对象转发。
     *
     * @param repository 无障碍用户意图仓库
     * @author Joker.X
     */
    fun bind(repository: A11yStoreRepository) {
        a11yStoreRepository = repository
    }

    /**
     * 读取用户是否希望无障碍服务保持开启。
     *
     * @return 用户意图，未保存时为 false
     * @author Joker.X
     */
    suspend fun isUserEnabled(): Boolean = a11yStoreRepository.isUserEnabled()

    /**
     * 记录用户对无障碍服务常驻的意图。
     *
     * 调用方多为系统服务回调，无法等待挂起结果，因此写入在应用作用域内异步落盘。
     *
     * @param enabled 是否希望保持开启
     * @author Joker.X
     */
    fun markUserEnabled(enabled: Boolean) {
        appScope.launch { a11yStoreRepository.setUserEnabled(enabled) }
    }

    /**
     * 判断是否已获得「写入安全设置」权限。
     *
     * @return 已授权时返回 true
     * @author Joker.X
     */
    fun isWriteSecureSettingsGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            AppRuntimeContext.application,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * 判断无障碍服务是否已被系统登记为启用。
     *
     * 该值与服务实例是否已连接不同，服务被系统杀死后开关仍可能处于启用状态。
     *
     * @return 已登记启用时返回 true
     * @author Joker.X
     */
    fun isServiceEnabled(): Boolean {
        val component = A11yPresence.serviceComponent ?: return false
        return readEnabledServices().contains(component)
    }

    /**
     * 观察系统已启用的无障碍服务集合。
     *
     * 用户在系统设置中手动开关无障碍后需要即时反映到页面，因此监听安全设置变化。
     *
     * @return 服务组件集合 Flow
     * @author Joker.X
     */
    fun observeEnabledServices(): Flow<Set<android.content.ComponentName>> = callbackFlow {
        val application = AppRuntimeContext.application
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(readEnabledServices())
            }
        }
        application.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            observer,
        )
        trySend(readEnabledServices())
        awaitClose { application.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    /**
     * 打开系统无障碍设置页面。
     *
     * @author Joker.X
     */
    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { AppRuntimeContext.application.startActivity(intent) }
            .onFailure { AppLogger.d("打开无障碍设置失败", it) }
    }

    /**
     * 关闭无障碍服务。
     *
     * @author Joker.X
     */
    fun stopService() {
        A11yPresence.requestStop()
    }

    /**
     * 幂等开启无障碍服务。
     *
     * 服务已登记时只等待连接结果，不重写服务列表，避免「已启用也先删除再加回」让系统销毁旧连接；
     * 并发调用由 [startMutex] 串行化，冷却窗口内不再写入安全设置。
     *
     * @param userRequested 用户是否主动请求开启，自动恢复不得重新登记已移除的组件
     * @return 本次调用结束时服务是否已连接
     * @author Joker.X
     */
    suspend fun startService(userRequested: Boolean): Boolean {
        if (A11yPresence.running.value) return true
        // 自动恢复只等待系统绑定，不占用主动授权的写入锁，也不重新登记已移除的组件。
        val registered = isServiceEnabled()
        // 已登记的请求只等待绑定，期间即使用户撤权也不能转入重新登记流程。
        if (!mayRegisterService(userRequested, registered)) return registered && awaitRunning()
        val settleDelay = restoreSettleDelayMillis()
        if (settleDelay > 0) {
            AppLogger.d("无障碍恢复延迟", "等待系统清理完成", settleDelay)
            delay(settleDelay.milliseconds)
        }
        return startMutex.withLock {
            val component = A11yPresence.serviceComponent ?: return@withLock false
            if (A11yPresence.running.value) return@withLock true
            // 冷却期内视为已在拉起，直接返回当前运行态，不重复写设置
            if (System.currentTimeMillis() - lastStartAttemptAt < START_COOLDOWN_MILLIS) {
                return@withLock A11yPresence.running.value
            }
            lastStartAttemptAt = System.currentTimeMillis()
            if (!registerService(component)) return@withLock false
            val started = awaitRunning()
            if (!started) {
                AppLogger.d("开启无障碍失败", "可能被系统限制修改安全设置")
            }
            started
        }
    }

    /**
     * 计算自动恢复无障碍服务前的静默等待时间。
     *
     * 应用安装更新或强制停止后，系统会异步移除该应用的无障碍服务并回写安全设置。
     * 若进程立即写回服务列表，系统随后完成的清理会移除刚写入的组件，
     * 使已排队的绑定在初始化阶段立即解绑，产生短命服务实例并残留系统侧 Binder 引用。
     *
     * @return 需要等待的毫秒数，无需等待时为 0
     * @author Joker.X
     */
    private fun restoreSettleDelayMillis(): Long {
        val application = AppRuntimeContext.application
        val lastUpdateTime = runCatching {
            application.packageManager.getPackageInfo(application.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        // 安装时间剩余窗口限制在常量内，避免系统时钟偏差导致长时间阻塞恢复
        val updateRemaining = (lastUpdateTime + UPDATE_SETTLE_MILLIS - System.currentTimeMillis())
            .coerceIn(0L, UPDATE_SETTLE_MILLIS)
        val processAge = (SystemClock.elapsedRealtime() - processStartElapsedMillis)
            .coerceAtLeast(0L)
        val processRemaining = (PROCESS_START_SETTLE_MILLIS - processAge)
            .coerceAtLeast(0L)
        return maxOf(updateRemaining, processRemaining)
    }

    /**
     * 等待服务进入连接状态。
     *
     * @return 超时前连接成功时为 true
     * @author Joker.X
     */
    private suspend fun awaitRunning(): Boolean =
        withTimeoutOrNull(START_WAIT_MILLIS) { A11yPresence.running.first { it } } == true

    /**
     * 读取系统已启用的无障碍服务列表。
     *
     * @return 服务组件集合
     * @author Joker.X
     */
    private fun readEnabledServices(): Set<android.content.ComponentName> {
        val value = runCatching {
            Settings.Secure.getString(
                AppRuntimeContext.application.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull()
        if (value.isNullOrEmpty()) return emptySet()
        return value.split(ENABLED_ACCESSIBILITY_SERVICES_SEPARATOR)
            .mapNotNull { android.content.ComponentName.unflattenFromString(it) }
            .toHashSet()
    }

    /**
     * 在写入前读取最新登记列表，保留其他服务的原始条目，读取失败时放弃写入。
     *
     * @param component 用户主动选择的服务
     * @return 服务已登记或系统接受写入时为 true
     */
    private fun registerService(component: android.content.ComponentName): Boolean = runCatching {
        val resolver = AppRuntimeContext.application.contentResolver
        val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val current = Settings.Secure.getString(resolver, key).orEmpty()
        if (current.split(ENABLED_ACCESSIBILITY_SERVICES_SEPARATOR).any {
                android.content.ComponentName.unflattenFromString(it) == component
            }
        ) return@runCatching true
        val value = listOf(current, component.flattenToShortString())
            .filter { it.isNotEmpty() }
            .joinToString(ENABLED_ACCESSIBILITY_SERVICES_SEPARATOR.toString())
        Settings.Secure.putString(resolver, key, value)
    }.onFailure { AppLogger.d("登记无障碍服务失败", it) }.getOrDefault(false)

    /**
     * 生成授予「写入安全设置」权限的 ADB 命令。
     *
     * @return ADB 命令文本
     * @author Joker.X
     */
    fun buildGrantCommand(): String {
        val application: Context = AppRuntimeContext.application
        return "adb shell pm grant ${application.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}"
    }
}

/**
 * 判断无障碍请求是否允许登记组件。
 *
 * @param userRequested 是否为用户主动开启
 * @param registered 请求开始时组件是否已登记
 * @return 仅用户主动开启未登记的组件时为 true
 */
internal fun mayRegisterService(userRequested: Boolean, registered: Boolean): Boolean =
    userRequested && !registered
