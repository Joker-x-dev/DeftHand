package com.joker.defthand.feature.user.api.network

import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.BindEmailRequest
import com.joker.defthand.core.model.request.BindQqRequest
import com.joker.defthand.core.model.request.UpdatePasswordRequest
import com.joker.defthand.core.model.request.UpdatePersonInfoRequest
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.feature.user.api.network.UserInfoService
import javax.inject.Inject

/**
 * 用户信息相关数据源实现类
 * 负责处理所有与用户信息相关的网络请求
 *
 * @param userInfoService 用户信息服务接口，用于发起实际的网络请求
 * @author Joker.X
 */
class UserInfoNetworkDataSourceImpl @Inject constructor(
    private val userInfoService: UserInfoService
) : BaseNetworkDataSource(), UserInfoNetworkDataSource {

    /**
     * 获取用户个人信息
     *
     * @return 用户个人信息响应数据
     * @author Joker.X
     */
    override suspend fun getPersonInfo(): NetworkResponse<User> {
        return userInfoService.getPersonInfo()
    }

    /**
     * 更新用户密码
     *
     * @param params 更新密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun updatePassword(params: UpdatePasswordRequest): NetworkResponse<Unit> {
        return userInfoService.updatePassword(params)
    }

    /**
     * 绑定邮箱
     *
     * @param params 绑定邮箱请求参数
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun bindEmail(params: BindEmailRequest): NetworkResponse<Unit> {
        return userInfoService.bindEmail(params)
    }

    /**
     * 绑定 QQ
     *
     * @param params 绑定 QQ 请求参数
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun bindQq(params: BindQqRequest): NetworkResponse<Unit> {
        return userInfoService.bindQq(params)
    }

    /**
     * 更新用户信息
     *
     * @param params 更新用户信息请求参数
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun updatePersonInfo(params: UpdatePersonInfoRequest): NetworkResponse<Unit> {
        return userInfoService.updatePersonInfo(params)
    }

    /**
     * 注销当前账号
     *
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun logoff(): NetworkResponse<Unit> {
        return userInfoService.logoff()
    }
}
