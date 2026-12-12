package com.joker.defthand.core.automation.privilege

import android.content.Context
import com.android.internal.app.IAppOpsService
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权 AppOps 服务。
 *
 * 用于把应用自身的敏感操作权限（通知、悬浮窗、无障碍等）直接置为允许，
 * 避免依赖用户在系统设置里逐项授权。
 *
 * @author Joker.X
 */
class CompatAppOpsService {

    /** 系统 AppOps Binder。 */
    val value: IAppOpsService = IAppOpsService.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.APP_OPS_SERVICE)) {
            "无法获取 appops 系统服务"
        },
    )
}
