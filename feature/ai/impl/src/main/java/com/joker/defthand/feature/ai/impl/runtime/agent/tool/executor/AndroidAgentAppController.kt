package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.model.entity.isSystemApp
import com.joker.defthand.feature.ai.impl.runtime.action.InstalledAppRegistry
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import kotlin.coroutines.cancellation.CancellationException

/**
 * 应用检索、启动与 URI 打开的 Android 实现。
 *
 * 检索优先使用进程级应用列表仓库，仓库尚未完成首次枚举时直接查询包管理器；启动按包管理器
 * 提供的启动入口执行，虚拟屏请求只在会话已建屏时下发。所有系统调用失败都转换为结果分支，
 * 不向调用方抛出异常，应用列表与包名不写入日志。
 *
 * @param context 应用上下文
 * @param screen 本轮屏幕目标会话
 * @author Joker.X
 */
internal class AndroidAgentAppController(
    private val context: Context = AppRuntimeContext.application,
    private val screen: AiRunScreenSession,
) : AgentAppController {

    /** 本应用包名。 */
    override val selfPackageName: String
        get() = context.packageName

    /**
     * 按关键词检索已安装应用。
     *
     * 应用名与包名同时参与匹配，名称或包名以关键词开头的条目排在前面；无启动入口的隐藏应用
     * 在仓库快照中直接排除，包管理器直查路径保留全部应用，由启动阶段给出明确原因。
     *
     * @param query 应用名或包名片段
     * @param includeSystem 是否包含系统应用
     * @param limit 最多返回数量
     * @return 检索结果
     * @author Joker.X
     */
    override fun search(query: String, includeSystem: Boolean, limit: Int): AgentAppSearch {
        val keyword = query.trim().lowercase()
        val snapshot = AppInfoRepository.appInfoMapFlow.value
        val candidates = if (snapshot.isNotEmpty()) {
            snapshot.values
                .filterNot { app -> app.hidden }
                .map { app -> AgentAppEntry(app.id, app.name, app.isSystem) }
        } else {
            enumerateInstalledApps() ?: return AgentAppSearch.Unavailable
        }
        val matched = candidates.asSequence()
            .filter { app -> includeSystem || !app.systemApp }
            .filter { app ->
                app.label.lowercase().contains(keyword) || app.packageName.lowercase().contains(keyword)
            }
            .sortedWith(
                compareBy<AgentAppEntry> { app ->
                    !app.label.lowercase().startsWith(keyword) &&
                        !app.packageName.lowercase().startsWith(keyword)
                }
                    .thenBy { app -> app.label.lowercase() }
                    .thenBy { app -> app.packageName },
            )
            .toList()
        return AgentAppSearch.Results(entries = matched.take(limit), matched = matched.size)
    }

    /**
     * 判断当前用户是否安装指定包名。
     *
     * @param packageName 包名
     * @return 已安装时为 true
     * @author Joker.X
     */
    override fun isInstalled(packageName: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

    /**
     * 按应用显示名解析包名。
     *
     * @param label 应用显示名
     * @return 包名，无法解析时为 null
     * @author Joker.X
     */
    override fun resolveLabel(label: String): String? = InstalledAppRegistry.resolve(label)

    /**
     * 启动已安装应用。
     *
     * @param packageName 已校验的包名
     * @param display 目标画布
     * @return 启动结果
     * @author Joker.X
     */
    override suspend fun launch(packageName: String, display: AgentLaunchDisplay): AgentAppLaunch {
        if (packageName == context.packageName) return AgentAppLaunch.SelfTarget
        // 启动应用属于界面动作：先按小窗设置解析本轮目标，开启小窗时此刻才建立虚拟屏会话，
        // AUTO 才能按用户预期把应用启动到小窗里，而不是落到主屏。
        screen.awaitForAction()
        val manager = context.packageManager
        runCatching { manager.getPackageInfo(packageName, 0) }.getOrNull()
            ?: return AgentAppLaunch.NotFound
        val intent = manager.getLaunchIntentForPackage(packageName)
            ?: return AgentAppLaunch.NoLaunchEntry
        val target = when (display) {
            AgentLaunchDisplay.MAIN -> VIRTUAL_OFF
            AgentLaunchDisplay.VIRTUAL -> if (AiDisplaySession.active) VIRTUAL_ON else null
            AgentLaunchDisplay.AUTO -> if (AiDisplaySession.active) VIRTUAL_ON else VIRTUAL_OFF
        } ?: return AgentAppLaunch.VirtualUnavailable
        // 虚拟屏会话不存在时显式请求虚拟屏不回落主屏，避免打断用户当前界面。
        if (target == VIRTUAL_ON) {
            val started = try {
                AiDisplaySession.startApp(packageName)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            }
            return if (started) {
                AgentAppLaunch.Started(packageName, labelOf(packageName), VIRTUAL_ON)
            } else {
                AgentAppLaunch.Rejected
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            AgentAppLaunch.Started(packageName, labelOf(packageName), VIRTUAL_OFF)
        }.getOrElse { error ->
            if (error is ActivityNotFoundException) AgentAppLaunch.NoLaunchEntry else AgentAppLaunch.Rejected
        }
    }

    /**
     * 使用系统外部应用打开 URI。
     *
     * @param uri 已校验的 URI 文本
     * @return 打开结果
     * @author Joker.X
     */
    override suspend fun openUri(uri: String): AgentUriOpen {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull()
            ?: return AgentUriOpen.Invalid
        val scheme = parsed.scheme?.lowercase() ?: return AgentUriOpen.SchemeUnsupported
        if (scheme in BLOCKED_SCHEMES) return AgentUriOpen.SchemeUnsupported
        val intent = Intent(Intent.ACTION_VIEW, parsed).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!canHandle(intent)) return AgentUriOpen.Unhandled
        return runCatching {
            context.startActivity(intent)
            AgentUriOpen.Opened(scheme)
        }.getOrElse { error ->
            if (error is ActivityNotFoundException) AgentUriOpen.Unhandled else AgentUriOpen.Rejected
        }
    }

    /**
     * 直接枚举包管理器中的应用。
     *
     * 仅在应用列表仓库尚未完成首次枚举时使用；枚举失败返回 null，由调用方给出不可用结果。
     *
     * @return 应用条目列表，枚举失败时为 null
     * @author Joker.X
     */
    private fun enumerateInstalledApps(): List<AgentAppEntry>? {
        val manager = context.packageManager
        return runCatching {
            manager.getInstalledApplications(0).mapNotNull { app ->
                val label = runCatching { manager.getApplicationLabel(app).toString() }
                    .getOrNull()
                    ?.trim()
                if (label.isNullOrEmpty()) return@mapNotNull null
                AgentAppEntry(
                    packageName = app.packageName,
                    label = label,
                    systemApp = app.isSystemApp,
                )
            }
        }.getOrNull()
    }

    /**
     * 读取应用显示名。
     *
     * @param packageName 包名
     * @return 显示名，读取失败时退回包名
     * @author Joker.X
     */
    private fun labelOf(packageName: String): String {
        val manager = context.packageManager
        return runCatching {
            val info = manager.getApplicationInfo(packageName, 0)
            manager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { label -> label.isNotBlank() } ?: packageName
    }

    /**
     * 判断是否有应用声明处理该 Intent。
     *
     * @param intent 待处理 Intent
     * @return 存在可处理应用时为 true
     * @author Joker.X
     */
    private fun canHandle(intent: Intent): Boolean {
        val manager = context.packageManager
        val resolved = runCatching {
            manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull()
        if (resolved != null) return true
        return runCatching {
            manager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
    }

    /** 实际画布取值与禁止打开的 scheme。 */
    private companion object {

        /** 物理主屏画布。 */
        const val VIRTUAL_OFF = "main"

        /** 后台虚拟屏画布。 */
        const val VIRTUAL_ON = "virtual"

        /** 不能交给外部应用打开的 scheme。 */
        val BLOCKED_SCHEMES = setOf("file", "javascript", "data", "vbscript", "blob")
    }
}