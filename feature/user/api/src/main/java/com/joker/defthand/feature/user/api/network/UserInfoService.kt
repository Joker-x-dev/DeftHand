package com.joker.defthand.feature.user.api.network

import androidx.annotation.Keep

import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.BindEmailRequest
import com.joker.defthand.core.model.request.BindQqRequest
import com.joker.defthand.core.model.request.UpdatePasswordRequest
import com.joker.defthand.core.model.request.UpdatePersonInfoRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * 用户信息相关接口
 *
 * @author Joker.X
 */
@Keep
interface UserInfoService {

    /**
     * 获取用户个人信息
     *
     * @return 用户信息响应
     * @author Joker.X
     */
    @GET("user/info/person")
    suspend fun getPersonInfo(): NetworkResponse<User>

    /**
     * 更新用户密码
     *
     * @param params 更新密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/info/updatePassword")
    suspend fun updatePassword(@Body params: UpdatePasswordRequest): NetworkResponse<Unit>

    /**
     * 绑定邮箱
     *
     * @param params 绑定邮箱请求参数
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/info/bindEmail")
    suspend fun bindEmail(@Body params: BindEmailRequest): NetworkResponse<Unit>

    /**
     * 绑定 QQ
     *
     * @param params 绑定 QQ 请求参数
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/info/bindQq")
    suspend fun bindQq(@Body params: BindQqRequest): NetworkResponse<Unit>

    /**
     * 更新用户信息
     *
     * @param params 更新用户信息请求参数
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/info/updatePerson")
    suspend fun updatePersonInfo(@Body params: UpdatePersonInfoRequest): NetworkResponse<Unit>

    /**
     * 注销当前账号
     *
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/info/logoff")
    suspend fun logoff(): NetworkResponse<Unit>
}
