package com.joker.defthand.core.network.service

import com.joker.defthand.core.model.network.NetworkResponse
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * 系统参数接口。
 *
 * 协议、隐私政策等长文本由服务端参数配置维护，客户端按参数键取用，
 * 正文更新无需发版。
 *
 * @author Joker.X
 */
interface ParamService {

    /**
     * 按参数键获取参数内容。
     *
     * 富文本类型参数返回 HTML 字符串，页面直接渲染。
     *
     * @param key 参数键
     * @return 参数内容响应
     * @author Joker.X
     */
    @GET("base/comm/param")
    suspend fun getParam(@Query("key") key: String): NetworkResponse<String>
}
