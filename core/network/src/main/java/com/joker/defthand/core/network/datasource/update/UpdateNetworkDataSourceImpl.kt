package com.joker.defthand.core.network.datasource.update

import com.joker.defthand.core.model.entity.AppVersionInfo
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.core.network.service.UpdateService
import javax.inject.Inject

/**
 * 应用更新数据源实现。
 *
 * @param updateService 应用更新接口
 * @author Joker.X
 */
class UpdateNetworkDataSourceImpl @Inject constructor(
    private val updateService: UpdateService,
) : BaseNetworkDataSource(), UpdateNetworkDataSource {

    override suspend fun checkVersion(versionCode: Int): NetworkResponse<AppVersionInfo> =
        updateService.checkVersion(versionCode = versionCode)
}
