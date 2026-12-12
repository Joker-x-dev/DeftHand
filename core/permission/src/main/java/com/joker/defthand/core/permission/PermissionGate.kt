package com.joker.defthand.core.permission

import com.joker.defthand.core.permission.R
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import androidx.compose.ui.unit.DpSize
import java.util.concurrent.atomic.AtomicLong

/**
 * 权限校验入口。
 *
 * 各业务模式在启动前调用 [ensure]：必须能力已就绪时直接回调放行，不做任何界面；
 * 缺失时弹出统一「权限缺失」底部弹层，用户在弹层内逐项开通，全部必须能力就绪后
 * 自动关闭并回调放行，用户放弃则回调拒绝。
 *
 * @author Joker.X
 */
object PermissionGate {

    /** 会话标识计数器。 */
    private val sessionCounter = AtomicLong(0L)

    /** 当前有效会话，0 表示无会话。 */
    private val activeSession = AtomicLong(0L)

    /**
     * 校验模式所需权限并放行或引导。
     *
     * @param mode 模式
     * @param onResult 结果回调：就绪或用户补齐后为 true，用户放弃为 false
     * @author Joker.X
     */
    fun ensure(mode: PermissionMode, onResult: (Boolean) -> Unit) {
        if (CapabilityState.isReady(mode)) {
            onResult(true)
            return
        }
        val token = sessionCounter.incrementAndGet()
        activeSession.set(token)
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(R.string.permission_dialog_title),
            // 去掉弹层默认内外边距，留白交给内容自身控制；背景沿用弹层默认（白色）。
            options = AppSheetOptions(
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            onDismissRequest = { finish(token, false, onResult) },
            content = {
                PermissionSheet(mode = mode, onFinish = { granted -> finish(token, granted, onResult) })
            },
        )
    }

    /**
     * 结束一次权限会话，仅首个结束请求生效，避免多宿主重复回调。
     *
     * @param token 会话标识
     * @param granted 是否已放行
     * @param onResult 结果回调
     * @author Joker.X
     */
    private fun finish(token: Long, granted: Boolean, onResult: (Boolean) -> Unit) {
        if (!activeSession.compareAndSet(token, 0L)) return
        AppBottomSheetState.hide()
        onResult(granted)
    }
}
