package com.joker.defthand.core.automation.privilege

import android.annotation.SuppressLint
import android.app.ApplicationPackageManager
import android.content.pm.IPackageManager
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权包管理器。
 *
 * 通过特权服务连接系统包管理 Binder，并用内部构造器包装成公开的 `ApplicationPackageManager`，
 * 使调用方可以像使用系统 API 一样枚举其他用户下的应用。
 *
 * @author Joker.X
 */
class CompatPackageManager {

    /** 系统包管理 Binder。 */
    val iPackageManager: IPackageManager = IPackageManager.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService("package")) {
            "无法获取 package 系统服务"
        },
    )

    /** 以特权身份执行查询的包管理器。 */
    val appPackageManager: ApplicationPackageManager = ApplicationPackageManager::class.java
        .getDeclaredConstructor(
            @SuppressLint("PrivateApi") Class.forName("android.app.ContextImpl"),
            IPackageManager::class.java,
        )
        .apply { isAccessible = true }
        .newInstance(
            AppRuntimeContext.application.baseContext,
            iPackageManager,
        )
}
