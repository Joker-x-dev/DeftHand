package com.joker.defthand

import androidx.lifecycle.ViewModel
import com.joker.defthand.core.data.update.AppUpdateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * 主界面 ViewModel
 *
 * 承载启动阶段的检查更新，让更新检查不依赖 Activity 生命周期：
 * 界面完成首帧后再发起请求，避免更新提示与界面初始化竞争窗口状态。
 *
 * @param appUpdateManager 应用更新管理器
 * @author Joker.X
 */
@HiltViewModel
class MainActivityViewModel @Inject constructor(
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    /** 启动检查是否已发起，避免界面重组时重复请求。 */
    private val launchChecked = AtomicBoolean(false)

    /**
     * 发起一次冷启动更新检查。
     *
     * 同一个 ViewModel 生命周期内只执行一次；手动检查走设置页入口。
     *
     * @author Joker.X
     */
    fun checkUpdateOnLaunch() {
        if (!launchChecked.compareAndSet(false, true)) return
        appUpdateManager.checkForUpdate()
    }
}
