package com.joker.defthand.core.permission

import java.util.concurrent.atomic.AtomicReference
import com.joker.defthand.core.permission.R
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import androidx.compose.ui.unit.DpSize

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

    /** 仅在应用内导航交接期间保留，进程重建不恢复原操作。 */
    private val returnAction = AtomicReference<(() -> Unit)?>(null)

    /**
     * 由连接页领取返回时的单次复检动作。
     * @return 从权限面板进入时的复检动作
     */
    fun takePrivilegeReturn(): (() -> Unit)? = returnAction.getAndSet(null)

    /** 从权限中心返回时的复检，与高级服务页面的嵌套导航隔离。 */
    private val centerReturn = AtomicReference<(() -> Unit)?>(null)

    /**
     * 由权限中心领取单次返回回调。
     * @return 仅从授权弹层进入时存在复检动作
     */
    fun takeCenterReturn(): (() -> Unit)? = centerReturn.getAndSet(null)

    /** 授权面板共享同一宿主。 */
    private val sessions = PermissionSessions { AppBottomSheetState.hide() }

    /**
     * 校验模式所需权限并放行或引导。
     *
     * @param mode 模式
     * @param onResult 结果回调：就绪或用户补齐后为 true，用户放弃为 false
     * @author Joker.X
     */
    fun ensure(mode: PermissionMode, onResult: (Boolean) -> Unit) {
        ensure(CapabilityRequest.all(mode.required, mode.optional), onResult)
    }

    /**
     * 共用模式、工具和授权续跑的弹层入口。
     * @param request 功能能力需求
     * @param onResult 放行或取消回调
     */
    fun ensure(request: CapabilityRequest, onResult: (Boolean) -> Unit) {
        if (request.resolve(CapabilityState.snapshot(request.observed)) != null) {
            onResult(true)
            return
        }
        val session = sessions.open(onResult) ?: return
        val recheck = { ensure(request, onResult) }
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(R.string.permission_dialog_title),
            // 去掉弹层默认内外边距，留白交给内容自身控制；背景沿用弹层默认（白色）。
            options = AppSheetOptions(
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            onDismissRequest = { session.finish(false) },
            content = {
                PermissionSheet(
                    request = request,
                    onPrivilege = {
                        session.transfer(returnAction, recheck, SystemEntry::toPrivilegeService)
                    },
                    onCenter = {
                        session.transfer(centerReturn, recheck, SystemEntry::toPermissionCenter)
                    },
                    onFinish = session::finish,
                )
            },
        )
    }
}
