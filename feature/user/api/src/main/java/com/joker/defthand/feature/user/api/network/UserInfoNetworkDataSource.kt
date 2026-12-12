package com.joker.defthand.feature.user.api.network

import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.BindEmailRequest
import com.joker.defthand.core.model.request.BindQqRequest
import com.joker.defthand.core.model.request.UpdatePasswordRequest
import com.joker.defthand.core.model.request.UpdatePersonInfoRequest

/**
 * 用户信息相关数据源接口
 *
 * @author Joker.X
 */
interface UserInfoNetworkDataSource {

    /**
     * 获取用户个人信息
     *
     * @return 用户信息响应
     * @author Joker.X
     */
    suspend fun getPersonInfo(): NetworkResponse<User>

    /**
     * 更新用户密码
     *
     * @param params 更新密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun updatePassword(params: UpdatePasswordRequest): NetworkResponse<Unit>

    /**
     * 绑定邮箱
     *
     * @param params 绑定邮箱请求参数
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun bindEmail(params: BindEmailRequest): NetworkResponse<Unit>

    /**
     * 绑定 QQ
     *
     * @param params 绑定 QQ 请求参数
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun bindQq(params: BindQqRequest): NetworkResponse<Unit>

    /**
     * 更新用户信息
     *
     * @param params 更新用户信息请求参数
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun updatePersonInfo(params: UpdatePersonInfoRequest): NetworkResponse<Unit>

    /**
     * 注销当前账号
     *
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun logoff(): NetworkResponse<Unit>
}
