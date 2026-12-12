package com.joker.defthand.feature.launch.api.repository

import com.joker.defthand.feature.launch.api.datastore.LaunchStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 启动流程本地存储仓库
 *
 * 收敛引导页展示标记的持久化入口，供首页判断是否需要打开引导页、引导页关闭时写回。
 *
 * @param launchStoreDataSource 启动流程本地数据源
 * @author Joker.X
 */
@Singleton
class LaunchStoreRepository @Inject internal constructor(
    private val launchStoreDataSource: LaunchStoreDataSource,
) {

    /**
     * 引导页是否已展示
     *
     * @return 已展示返回 true
     * @author Joker.X
     */
    suspend fun isGuideShown(): Boolean = launchStoreDataSource.readGuideShown()

    /**
     * 标记引导页已展示
     *
     * @author Joker.X
     */
    suspend fun markGuideShown() {
        launchStoreDataSource.writeGuideShown()
    }
}
