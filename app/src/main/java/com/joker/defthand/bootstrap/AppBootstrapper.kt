package com.joker.defthand.bootstrap

import android.app.Application

/**
 * 应用启动引导器。
 *
 * 启动初始化按阶段拆分为独立引导器，由 `Application` 按列表顺序依次执行，
 * 避免启动逻辑集中在一个类里。
 *
 * @author Joker.X
 */
interface AppBootstrapper {

    /**
     * 执行本阶段初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    fun boot(application: Application)
}
