package com.joker.defthand.core.datastore.datasource.a11y

/**
 * 无障碍用户意图本地数据源。
 *
 * 记录用户是否希望无障碍服务保持开启：服务连接后置为 true，用户显式关闭时置为 false。
 * 应用启动或回到前台时据此自动恢复无障碍，避免每次启动都要手动点击开启。
 *
 * 只负责键值持久化，不持有进程内状态，也不直接操作无障碍服务。
 *
 * @author Joker.X
 */
interface A11yStoreDataSource {

    /**
     * 读取用户是否希望无障碍服务保持开启。
     *
     * @return 用户意图，未保存时为 false
     * @author Joker.X
     */
    suspend fun isUserEnabled(): Boolean

    /**
     * 保存用户对无障碍服务常驻的意图。
     *
     * @param enabled 是否希望保持开启
     * @author Joker.X
     */
    suspend fun setUserEnabled(enabled: Boolean)
}
