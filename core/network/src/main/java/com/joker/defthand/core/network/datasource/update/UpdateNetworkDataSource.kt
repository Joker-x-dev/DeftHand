package com.joker.defthand.core.network.datasource.update

import com.joker.defthand.core.model.entity.AppVersionInfo
import com.joker.defthand.core.model.network.NetworkResponse

/**
 * 应用更新数据源接口。
 *
 * @author Joker.X
 */
interface UpdateNetworkDataSource {

    /**
     * 检查应用版本。
     *
     * @param versionCode 当前应用的版本代码
     * @return 最新版本信息响应
     * @author Joker.X
     */
    suspend fun checkVersion(versionCode: Int): NetworkResponse<AppVersionInfo>
}
