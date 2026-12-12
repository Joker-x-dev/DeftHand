package com.joker.defthand.feature.system.impl.viewmodel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppSnackbar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import priv.kit.core.Privilege
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 电脑 ADB 子标签 ViewModel。
 *
 * 提供在电脑上一次性执行的启动命令，用户执行后即可拉起特权服务。
 *
 * @author Joker.X
 */
@HiltViewModel
class PrivilegeAdbViewModel @Inject constructor() : BaseViewModel() {

    /** 电脑 ADB 启动命令：在电脑上执行一次即可拉起特权服务。 */
    val adbCommand: String by lazy { "adb shell ${Privilege.nativeStarterCommand}" }

    /**
     * 复制电脑 ADB 启动命令到剪贴板。
     *
     * @author Joker.X
     */
    fun onCopyAdbCommand() {
        val clipboard = AppRuntimeContext.application
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("adb", adbCommand))
        AppSnackbar.show(SystemRes.string.privilege_adb_copied)
    }
}
