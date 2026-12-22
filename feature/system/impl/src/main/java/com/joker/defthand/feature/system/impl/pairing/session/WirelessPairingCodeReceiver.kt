package com.joker.defthand.feature.system.impl.pairing.session

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingCoordinator
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 无线调试配对码输入广播接收器。
 *
 * 从通知的 RemoteInput 结果中取出配对码与配对端口并交给配对协调器；
 * 通过 goAsync 在广播超时前等待配对结果，避免进程在配对过程中被冻结。
 *
 * @author Joker.X
 */
internal class WirelessPairingCodeReceiver : BroadcastReceiver() {

    /**
     * 处理通知栏输入的配对码。
     *
     * @param context 上下文
     * @param intent 回复广播意图
     * @author Joker.X
     */
    override fun onReceive(context: Context, intent: Intent) {
        val rawCode = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(WirelessPairingNotifier.KEY_CODE)
            ?.toString()
            ?: return
        val port = intent.getIntExtra(WirelessPairingNotifier.EXTRA_PORT, -1).takeIf { it > 0 }
        val pendingResult = goAsync()
        val job = WirelessPairingCoordinator.submit(rawCode, port)
        if (job == null) {
            pendingResult.finish()
            return
        }
        appScope.launch {
            try {
                withTimeoutOrNull(HOLD_TIMEOUT_MILLIS) { job.join() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {

        /** 广播结果持有上限，低于系统广播超时限制。 */
        private const val HOLD_TIMEOUT_MILLIS = 8_000L
    }
}
