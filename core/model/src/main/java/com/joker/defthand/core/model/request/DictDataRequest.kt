package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 字典数据请求体。
 *
 * 后端按字典类型键返回对应字典项，不传类型时返回全部字典。
 *
 * @param types 字典类型键集合
 * @author Jo
 */
@Serializable
data class DictDataRequest(
    val types: List<String>,
)
