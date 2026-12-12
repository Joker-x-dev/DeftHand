package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 公共分页请求模型
 *
 * 所有分页接口共用，避免各业务重复定义分页参数。
 *
 * @param page 页码
 * @param size 每页大小
 * @author Joker.X
 */
@Serializable
data class PageRequest(
    /** 页码 */
    val page: Int = 1,
    /** 每页大小 */
    val size: Int = 20,
)
