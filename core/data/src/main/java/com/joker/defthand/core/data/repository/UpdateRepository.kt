package com.joker.defthand.core.data.repository

import com.joker.defthand.core.model.entity.AppVersionInfo
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.datasource.update.UpdateNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 应用更新仓库。
 *
 * 只负责按版本代码查询最新版本，是否提示更新与下载安装由更新管理器决定。
 *
 * @param updateNetworkDataSource 应用更新网络数据源
 * @author Joker.X
 */
class UpdateRepository @Inject constructor(
    private val updateNetworkDataSource: UpdateNetworkDataSource,
) {

    /**
     * 检查最新版本。
     *
     * @param versionCode 当前应用的版本代码
     * @return 最新版本信息的响应流
     * @author Joker.X
     */
    fun checkVersion(versionCode: Int): Flow<NetworkResponse<AppVersionInfo>> = flow {
        emit(updateNetworkDataSource.checkVersion(versionCode))
    }.flowOn(Dispatchers.IO)
}
