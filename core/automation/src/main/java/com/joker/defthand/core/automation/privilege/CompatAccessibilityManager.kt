package com.joker.defthand.core.automation.privilege

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.IAccessibilityServiceClient
import android.content.Context
import android.os.IBinder
import android.view.accessibility.IAccessibilityManager
import com.joker.defthand.core.foundation.util.AndroidTargetCompat
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权无障碍管理器。
 *
 * 自动化模式通过 `registerUiTestAutomationService` 注册 UiAutomation 来读取节点，
 * 不占用系统无障碍开关；同时提供占用检测，避免与其他自动化工具冲突。
 *
 * @author Joker.X
 */
class CompatAccessibilityManager {

    /** 系统无障碍管理 Binder。 */
    val value: IAccessibilityManager = IAccessibilityManager.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.ACCESSIBILITY_SERVICE)) {
            "无法获取 accessibility 系统服务"
        },
    )

    /**
     * 注册 UiTestAutomation 服务。
     *
     * Android 14 起该方法增加了 userId 参数，需要按版本选择签名。
     *
     * @param owner 生命周期 Binder
     * @param client 无障碍事件客户端
     * @param info 服务信息
     * @param userId 目标用户
     * @param flags 连接标志
     * @author Joker.X
     */
    fun registerUiTestAutomationService(
        owner: IBinder,
        client: IAccessibilityServiceClient,
        info: AccessibilityServiceInfo,
        userId: Int,
        flags: Int,
    ): Unit = if (AndroidTargetCompat.UPSIDE_DOWN_CAKE) {
        value.registerUiTestAutomationService(owner, client, info, userId, flags)
    } else {
        value.registerUiTestAutomationService(owner, client, info, flags)
    }

    /**
     * 注销 UiTestAutomation 服务。
     *
     * @param client 无障碍事件客户端
     * @author Joker.X
     */
    fun unregisterUiTestAutomationService(client: IAccessibilityServiceClient) {
        value.unregisterUiTestAutomationService(client)
    }

    /**
     * 判断 UiAutomation 是否已被占用。
     *
     * 系统未提供公开查询接口，因此解析无障碍服务的 dump 文本。
     *
     * @return 被占用时返回 true
     * @author Joker.X
     */
    fun isUiAutomationRunning(): Boolean {
        val serviceDump = value.asBinder().dump()
        check(serviceDump.isNotBlank()) { "AccessibilityManagerService dump 为空" }
        return containsUiAutomation(serviceDump)
    }
}

/** 新版 dump 中的 Ui Automation 标记。 */
private val uiAutomationDumpRegex = Regex("""\bUi Automation\[""")

/** 旧版 dump 中的用户状态段。 */
private val legacyUserStateDumpRegex = Regex("""User state\[attributes:\{([\s\S]*?)services:\{""")

/** 旧版 dump 中当前用户的标记。 */
private val legacyCurrentUserRegex = Regex("""\bcurrentUser\s*=\s*true\b""")

/** 旧版 dump 中的服务标记。 */
private val legacyUiAutomationDumpRegex = Regex("""\bService\[""")

/**
 * 判断无障碍服务 dump 中是否存在 UiAutomation。
 *
 * @param dump dump 文本
 * @return 存在时返回 true
 * @author Joker.X
 */
fun containsUiAutomation(dump: String): Boolean {
    if (uiAutomationDumpRegex.containsMatchIn(dump)) return true
    return legacyUserStateDumpRegex.findAll(dump).any { result ->
        val attributes = result.groupValues[1]
        legacyCurrentUserRegex.containsMatchIn(attributes) &&
            legacyUiAutomationDumpRegex.containsMatchIn(attributes)
    }
}
