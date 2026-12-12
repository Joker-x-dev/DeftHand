package com.joker.defthand.core.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.UserHandle
import androidx.core.content.ContextCompat
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.core.model.entity.isSystemApp
import com.joker.defthand.core.model.entity.toAppInfoCompat
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 应用信息仓库。
 *
 * 规则匹配需要按包名查询应用名称、版本号与是否为系统应用，且匹配发生在无障碍事件回调中，
 * 必须同步读取，因此应用列表以进程级 [StateFlow] 缓存。
 *
 * 应用安装、更新与卸载通过广播与桌面回调监听后增量刷新，避免每次事件都枚举全部应用。
 *
 * @author Joker.X
 */
object AppInfoRepository {

    /** 应用包管理器查询标志。 */
    val packageFlags = PackageManager.MATCH_UNINSTALLED_PACKAGES

    /**
     * 应用总数低于该值即认为枚举被 ROM 或权限限制。
     *
     * 不使用「第三方应用数量」判据：模拟器与部分纯净系统本身就几乎没有第三方应用，会误报。
     */
    private const val RESTRICTED_TOTAL_THRESHOLD = 20

    private val _appInfoMapFlow = MutableStateFlow<Map<String, AppInfo>>(emptyMap())

    /** 全部应用信息，键为应用包名。 */
    val appInfoMapFlow: StateFlow<Map<String, AppInfo>> = _appInfoMapFlow

    /** 系统应用包名集合。 */
    val systemAppsFlow: StateFlow<Set<String>> by lazy {
        appInfoMapFlow
            .map { map -> map.filterValues { it.isSystem }.keys }
            .stateIn(appScope, SharingStarted.Eagerly, emptySet())
    }

    /**
     * 应用列表是否被系统或权限限制。
     *
     * 部分 ROM（如小米 HyperOS）在没有「应用列表」权限时只会返回极少量应用，
     * 此时界面需要引导用户授权，否则应用规则会整体失效。
     */
    val appListRestrictedFlow: MutableStateFlow<Boolean> = MutableStateFlow(false)

    private val refreshMutex = Mutex()
    private val changedAppIds = MutableStateFlow(emptySet<String>())
    private var monitorRegistered = false

    /**
     * 将包信息转换为应用信息。
     *
     * @param hidden 显式指定是否为无界面应用，为空时按系统应用与启动界面推断
     * @return 应用信息
     * @author Joker.X
     */
    fun PackageInfo.toAppInfo(hidden: Boolean? = null): AppInfo {
        val packageManager = AppRuntimeContext.application.packageManager
        val system = applicationInfo?.isSystemApp ?: false
        return AppInfo(
            id = packageName,
            name = applicationInfo?.let { info ->
                runCatching { info.loadLabel(packageManager).toString() }.getOrDefault(packageName)
            } ?: packageName,
            versionCode = toAppInfoCompat(),
            versionName = versionName,
            isSystem = system,
            mtime = lastUpdateTime,
            hidden = hidden ?: (system && !hasLaunchActivity(packageName)),
        )
    }

    /**
     * 判断应用是否存在可启动界面。
     *
     * @param packageName 应用包名
     * @return 存在可启动界面时返回 true
     * @author Joker.X
     */
    private fun hasLaunchActivity(packageName: String): Boolean {
        val packageManager = AppRuntimeContext.application.packageManager
        return packageManager.getLaunchIntentForPackage(packageName) != null ||
            runCatching {
                packageManager.queryIntentActivities(
                    Intent().setPackage(packageName),
                    PackageManager.MATCH_DISABLED_COMPONENTS,
                ).isNotEmpty()
            }.getOrDefault(true)
    }

    /**
     * 全量刷新应用列表。
     *
     * @author Joker.X
     */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val application = AppRuntimeContext.application
            val packageManager = application.packageManager
            val newMap = HashMap<String, AppInfo>()
            val packages = runCatching {
                packageManager.getInstalledPackages(packageFlags)
            }.getOrElse { error ->
                AppLogger.d("枚举应用失败", error)
                emptyList()
            }
            packages.forEach { packageInfo ->
                newMap[packageInfo.packageName] = packageInfo.toAppInfo()
            }
            // 应用总数过少说明枚举被 ROM 或权限限制，需要兜底并提示授权
            val restricted = newMap.size < RESTRICTED_TOTAL_THRESHOLD
            if (restricted) {
                fillVisibleApps(newMap)
            }
            appListRestrictedFlow.value = restricted
            _appInfoMapFlow.value = newMap
            AppLogger.d(
                "应用列表已刷新",
                "total=${newMap.size}",
                "thirdParty=${newMap.count { !it.value.isSystem }}",
                "restricted=$restricted",
            )
        }
    }

    /**
     * 兜底枚举有启动界面的应用。
     *
     * 应用列表权限受限时，至少把能通过隐式意图解析到的应用补进列表，
     * 避免应用规则完全失效。
     *
     * @param newMap 待补充的应用映射
     * @author Joker.X
     */
    private fun fillVisibleApps(newMap: HashMap<String, AppInfo>) {
        val packageManager = AppRuntimeContext.application.packageManager
        val visiblePackages = arrayOf(Intent.ACTION_MAIN, Intent.ACTION_VIEW)
            .flatMap { action ->
                runCatching {
                    packageManager.queryIntentActivities(
                        Intent(action),
                        PackageManager.MATCH_DISABLED_COMPONENTS,
                    )
                }.getOrDefault(emptyList())
            }
            .map { it.activityInfo.packageName }
            .toSet()
        visiblePackages.filterNot { newMap.containsKey(it) }.forEach { packageName ->
            val info = runCatching {
                packageManager.getPackageInfo(packageName, packageFlags)
            }.getOrNull() ?: return@forEach
            newMap[packageName] = info.toAppInfo(hidden = false)
        }
    }

    /**
     * 增量刷新指定应用。
     *
     * @param appIds 发生变更的应用包名集合
     * @author Joker.X
     */
    private suspend fun updatePartAppInfo(appIds: Set<String>) = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val newMap = HashMap(_appInfoMapFlow.value)
            val packageManager = AppRuntimeContext.application.packageManager
            appIds.forEach { appId ->
                val info = runCatching {
                    packageManager.getPackageInfo(appId, packageFlags)
                }.getOrNull()
                if (info != null) newMap[appId] = info.toAppInfo() else newMap.remove(appId)
            }
            _appInfoMapFlow.value = newMap
        }
    }

    /**
     * 主动触发一次应用列表刷新。
     *
     * @author Joker.X
     */
    fun requestRefresh() {
        appScope.launch { refresh() }
    }

    /**
     * 注册应用变更监听并完成首次刷新。
     *
     * @author Joker.X
     */
    fun initialize() {
        if (!monitorRegistered) {
            monitorRegistered = true
            registerMonitor()
            observeChangedApps()
        }
        appScope.launch { refresh() }
    }

    /**
     * 合并短时间内的应用变更后统一增量刷新。
     *
     * @author Joker.X
     */
    @OptIn(FlowPreview::class)
    private fun observeChangedApps() {
        appScope.launch {
            changedAppIds
                .debounce(1500.milliseconds)
                .filter { it.isNotEmpty() }
                .collect { appIds ->
                    changedAppIds.update { it - appIds }
                    runCatching { updatePartAppInfo(appIds) }
                        .onFailure { AppLogger.d("增量刷新应用失败", it) }
                }
        }
    }

    /**
     * 注册包变更广播与桌面应用回调。
     *
     * @author Joker.X
     */
    private fun registerMonitor() {
        val application = AppRuntimeContext.application
        val onChanged: (String) -> Unit = { appId ->
            changedAppIds.update { it + appId }
        }
        ContextCompat.registerReceiver(
            application,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    intent?.data?.schemeSpecificPart?.let(onChanged)
                }
            },
            IntentFilter().apply {
                arrayOf(
                    Intent.ACTION_PACKAGE_ADDED,
                    Intent.ACTION_PACKAGE_REPLACED,
                    Intent.ACTION_PACKAGE_REMOVED,
                ).forEach(::addAction)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        runCatching {
            val launcherApps =
                application.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            launcherApps.registerCallback(object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) =
                    onChanged(packageName)

                override fun onPackageChanged(packageName: String, user: UserHandle) =
                    onChanged(packageName)

                override fun onPackageRemoved(packageName: String, user: UserHandle) =
                    onChanged(packageName)

                override fun onPackagesAvailable(
                    packageNames: Array<String>,
                    user: UserHandle,
                    replacing: Boolean,
                ) = Unit

                override fun onPackagesUnavailable(
                    packageNames: Array<String>,
                    user: UserHandle,
                    replacing: Boolean,
                ) = Unit
            })
        }
    }
}
