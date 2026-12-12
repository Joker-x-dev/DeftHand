package com.joker.defthand.feature.user.api.repository

import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.BindEmailRequest
import com.joker.defthand.core.model.request.BindQqRequest
import com.joker.defthand.core.model.request.UpdatePasswordRequest
import com.joker.defthand.core.model.request.UpdatePersonInfoRequest
import com.joker.defthand.feature.user.api.network.UserInfoNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 用户信息相关仓库
 *
 * @param userInfoNetworkDataSource 用户信息网络数据源
 * @author Joker.X
 */
class UserInfoRepository @Inject internal constructor(
    private val userInfoNetworkDataSource: UserInfoNetworkDataSource
) {
    /**
     * 获取用户个人信息
     *
     * @return 用户信息 Flow
     * @author Joker.X
     */
    fun getPersonInfo(): Flow<NetworkResponse<User>> = flow {
        emit(userInfoNetworkDataSource.getPersonInfo())
    }.flowOn(Dispatchers.IO)

    /**
     * 更新用户密码
     *
     * @param params 更新密码请求参数
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun updatePassword(params: UpdatePasswordRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(userInfoNetworkDataSource.updatePassword(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 绑定邮箱
     *
     * @param params 绑定邮箱请求参数
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun bindEmail(params: BindEmailRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(userInfoNetworkDataSource.bindEmail(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 绑定 QQ
     *
     * @param params 绑定 QQ 请求参数
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun bindQq(params: BindQqRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(userInfoNetworkDataSource.bindQq(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 更新用户信息
     *
     * @param params 更新用户信息请求参数
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun updatePersonInfo(params: UpdatePersonInfoRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(userInfoNetworkDataSource.updatePersonInfo(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 注销当前账号
     *
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun logoff(): Flow<NetworkResponse<Unit>> = flow {
        emit(userInfoNetworkDataSource.logoff())
    }.flowOn(Dispatchers.IO)
}
