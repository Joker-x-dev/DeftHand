package com.joker.defthand.feature.system.impl.pairing.session

import android.view.Display
import com.joker.defthand.core.accessibility.A11yQueryResult
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.breadthFirst
import com.joker.defthand.core.automation.privilege.adb.AdbMdnsDiscovery
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.system.impl.pairing.PairingCodeParser
import com.joker.defthand.feature.system.impl.pairing.SystemPickers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * 系统无线调试配对码读取器。
 *
 * 配对会话期间观察系统设置窗口变化，读取配对弹窗文本并解析配对码与端口，
 * 无障碍可用时自动提交，用户无需回到应用输入。
 *
 * @author Joker.X
 */
internal object PairingCodeReader {

    /** 窗口变化后的稳定等待时长。 */
    private const val SETTLE_MILLIS = 300L

    /** 兜底轮询间隔。 */
    private const val POLL_INTERVAL_MILLIS = 500L

    /** 无障碍窗口查询超时。 */
    private const val QUERY_TIMEOUT_MILLIS = 1_500L

    /** 单个窗口最多读取的节点数。 */
    private const val MAX_NODES = 400

    /** 系统设置包名解析失败时的回退值。 */
    private const val SETTINGS_FALLBACK_PACKAGE = "com.android.settings"

    /**
     * 持续读取系统配对窗口并自动提交未尝试过的配对码。
     *
     * @param discovery 配对服务发现状态
     * @param waiting 当前是否等待输入配对码
     * @param onCode 提交配对码与端口
     * @author Joker.X
     */
    suspend fun run(
        discovery: StateFlow<AdbMdnsDiscovery>,
        waiting: () -> Boolean,
        onCode: suspend (String, Int) -> Unit,
    ) {
        val settings = SystemPickers.settingsPackage(
            AppRuntimeContext.application.packageManager,
        ) ?: SETTINGS_FALLBACK_PACKAGE
        val tried = mutableSetOf<String>()
        val ticks = flow {
            while (true) {
                emit(Unit)
                delay(POLL_INTERVAL_MILLIS)
            }
        }
        val events = A11yRuntime.eventsFor(Display.DEFAULT_DISPLAY)
            .filter { it.packageName?.toString() == settings }
            .map { Unit }
        merge(ticks, events, discovery.map { Unit })
            .conflate()
            .collect {
                delay(SETTLE_MILLIS)
                if (!waiting()) return@collect
                val found = discovery.value as? AdbMdnsDiscovery.Found
                val windows = readSettingsWindowTexts(settings)
                for (texts in windows) {
                    val reading = PairingCodeParser.read(texts)
                    val attempt = PairingCodeParser.attempt(
                        reading = reading,
                        portFound = found != null,
                        waiting = waiting(),
                        tried = tried,
                    ) ?: continue
                    val port = attempt.port ?: found?.port ?: continue
                    tried += attempt.code
                    onCode(attempt.code, port)
                    break
                }
            }
    }

    /**
     * 读取系统设置窗口中可见的文本节点。
     *
     * @param settings 系统设置包名
     * @return 每个系统设置窗口对应的文本列表
     * @author Joker.X
     */
    private suspend fun readSettingsWindowTexts(settings: String): List<List<String>> {
        val result = A11yRuntime.query(timeoutMillis = QUERY_TIMEOUT_MILLIS) {
            A11yRuntime.windowsOn(Display.DEFAULT_DISPLAY).mapNotNull { window ->
                val root = window.root ?: return@mapNotNull null
                if (root.packageName?.toString() != settings) return@mapNotNull null
                root.breadthFirst(MAX_NODES)
                    .mapNotNull { node -> node.text?.toString()?.takeIf(String::isNotBlank) }
                    .toList()
            }
        }
        return when (result) {
            is A11yQueryResult.Completed -> result.value
            else -> emptyList()
        }
    }
}
