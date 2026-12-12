package com.joker.defthand.core.automation.privilege

import android.content.Context
import android.view.IWindowManager
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权 WindowManager。
 *
 * 目前只提供旋转状态查询与冻结/解冻：UiAutomation 连接时会保存初始旋转状态，
 * 断开时恢复，避免自动化过程留下被冻结的旋转。
 *
 * @author Joker.X
 */
class CompatWindowManager {

    /** 系统窗口管理 Binder。 */
    val value: IWindowManager = IWindowManager.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.WINDOW_SERVICE)) {
            "无法获取 window 系统服务"
        },
    )

    companion object {
        private const val ROTATION_WITHOUT_CALLER = 1
        private const val ROTATION_WITH_CALLER = 2

        /** `freezeRotation` 的隐藏方法签名标记。 */
        private val freezeRotationType by lazy {
            IWindowManager::class.detectHiddenMethod(
                "freezeRotation",
                ROTATION_WITHOUT_CALLER to listOf(Int::class),
                ROTATION_WITH_CALLER to listOf(Int::class, String::class),
            )
        }

        /** `thawRotation` 的隐藏方法签名标记。 */
        private val thawRotationType by lazy {
            IWindowManager::class.detectHiddenMethod(
                "thawRotation",
                ROTATION_WITHOUT_CALLER to emptyList(),
                ROTATION_WITH_CALLER to listOf(String::class),
            )
        }
    }

    /** 当前是否已冻结旋转。 */
    val isRotationFrozen: Boolean
        get() = value.isRotationFrozen

    /** 默认屏幕当前旋转方向。 */
    val defaultDisplayRotation: Int
        get() = value.defaultDisplayRotation

    /**
     * 冻结旋转到指定方向。
     *
     * @param rotation 目标旋转方向
     * @param caller 调用方标识，用于新版签名
     * @author Joker.X
     */
    fun freezeRotation(rotation: Int, caller: String) = when (freezeRotationType) {
        ROTATION_WITHOUT_CALLER -> value.freezeRotation(rotation)
        ROTATION_WITH_CALLER -> value.freezeRotation(rotation, caller)
        else -> throw NoSuchMethodException("IWindowManager.freezeRotation")
    }

    /**
     * 解冻旋转。
     *
     * @param caller 调用方标识，用于新版签名
     * @author Joker.X
     */
    fun thawRotation(caller: String) = when (thawRotationType) {
        ROTATION_WITHOUT_CALLER -> value.thawRotation()
        ROTATION_WITH_CALLER -> value.thawRotation(caller)
        else -> throw NoSuchMethodException("IWindowManager.thawRotation")
    }
}
