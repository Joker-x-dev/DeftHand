package com.joker.defthand.core.data.repository

import com.joker.defthand.core.datastore.datasource.a11y.A11yStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 无障碍用户意图仓库。
 *
 * 收敛「用户是否希望无障碍服务保持开启」的读写，供自动恢复无障碍与规则服务开关判断。
 *
 * @param a11yStoreDataSource 无障碍用户意图本地数据源
 * @author Joker.X
 */
@Singleton
class A11yStoreRepository @Inject constructor(
    private val a11yStoreDataSource: A11yStoreDataSource,
) {

    /**
     * 读取用户是否希望无障碍服务保持开启。
     *
     * @return 用户意图，未保存时为 false
     * @author Joker.X
     */
    suspend fun isUserEnabled(): Boolean = a11yStoreDataSource.isUserEnabled()

    /**
     * 保存用户对无障碍服务常驻的意图。
     *
     * @param enabled 是否希望保持开启
     * @author Joker.X
     */
    suspend fun setUserEnabled(enabled: Boolean) {
        a11yStoreDataSource.setUserEnabled(enabled)
    }
}
