package com.joker.defthand.core.network.service

import com.joker.defthand.core.model.entity.AppVersionInfo
import com.joker.defthand.core.model.network.NetworkResponse
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * 应用更新接口。
 *
 * @author Joker.X
 */
interface UpdateService {

    /**
     * 检查应用版本。
     *
     * @param versionCode 当前应用的版本代码
     * @param type 平台类型，0 为 Android
     * @return 最新版本信息
     * @author Joker.X
     */
    @GET("update/version/check")
    suspend fun checkVersion(
        @Query("versionCode") versionCode: Int,
        @Query("type") type: Int = 0,
    ): NetworkResponse<AppVersionInfo>
}
