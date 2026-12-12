package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.foundation.util.log.AppLogger
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Root 可用性探测。
 *
 * 通过执行一次 `su -c id` 判断设备是否存在可用的 Root 提供者，与 priv-kit 的内部探测保持一致；
 * 只做读取判断，不会主动申请或修改 Root 权限。
 *
 * @author Joker.X
 */
object RootSupport {

    /** 探测超时时间，避免无 Root 设备长时间阻塞。 */
    private const val PROBE_TIMEOUT_MILLIS = 3_000L

    /**
     * 探测设备是否存在可用的 Root。
     *
     * 在 IO 线程执行，避免阻塞调用方；命令不可执行、超时或输出不含 `uid=0` 都视为不可用。
     *
     * @return 可用时返回 true
     * @author Joker.X
     */
    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
        } catch (e: Exception) {
            AppLogger.d("Root 探测命令执行失败", e)
            return@withContext false
        }
        try {
            if (!process.waitFor(PROBE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) return@withContext false
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.exitValue() == 0 && output.contains("uid=0")
        } catch (e: Exception) {
            AppLogger.d("Root 探测读取失败", e)
            false
        } finally {
            runCatching { process.destroy() }
        }
    }
}
