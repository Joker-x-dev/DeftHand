package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.foundation.util.log.AppLogger
import priv.kit.core.Privilege
import priv.kit.core.PrivilegeConfig

/**
 * 特权服务所有者生命周期配置。
 *
 * 「所有者」是当前承载特权的应用进程。后台常驻开启时允许特权服务在所有者死亡后
 * 延迟回收并主动重连，关闭时随所有者进程立即退出，避免应用被静默拉起。
 *
 * @author Joker.X
 */
object PrivilegeOwnerLifecycle {

    /** 规则服务开启时，所有者死亡后保留特权服务的时间。 */
    private const val FOLLOW_DEATH_DELAY_MILLIS = 10 * 60 * 1000L

    /** 应用重启时等待被动重连的时间。 */
    private const val APP_RESTART_PASSIVE_TIMEOUT_MILLIS = 5_000L

    /**
     * 按后台常驻开关配置特权服务生命周期。
     *
     * 开启时所有者进程死亡后保留特权服务并主动重连，应用可被自动拉起；
     * 关闭时特权服务随所有者进程退出，应用结束运行后不会被再次启动。
     *
     * @param backgroundResident 是否启用后台常驻
     * @author Joker.X
     */
    fun configure(backgroundResident: Boolean) {
        PrivilegeConfig.configure(
            followDeathDelayMillis = if (backgroundResident) FOLLOW_DEATH_DELAY_MILLIS else 0L,
            activeReconnectOnOwnerDeath = backgroundResident,
        )
    }

    /**
     * 通知特权服务本次为应用重启，允许被动重连。
     *
     * @author Joker.X
     */
    fun prepareAppRestart() {
        runCatching {
            Privilege.prepareOwnerRestart(APP_RESTART_PASSIVE_TIMEOUT_MILLIS)
        }.onFailure { error ->
            AppLogger.d("准备应用重启失败", error)
        }
    }
}
