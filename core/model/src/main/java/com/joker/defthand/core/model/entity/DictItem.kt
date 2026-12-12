package com.joker.defthand.core.model.entity

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * 字典项。
 *
 * 对应后端字典表的单条数据，字典按类型键分组下发；[value] 可能是文本也可能是数字，
 * 因此保留原始 JSON 值，由使用方按类型取值。
 *
 * @param id 字典项 ID
 * @param name 字典项名称
 * @param value 字典项取值
 * @param typeId 所属字典类型 ID
 * @param parentId 上级字典项 ID
 * @param orderNum 排序值
 * @author Joker.X
 */
@Serializable
data class DictItem(
    val id: Long = 0,
    val name: String = "",
    val value: JsonElement? = null,
    val typeId: Long = 0,
    val parentId: Long? = null,
    val orderNum: Int = 0,
) {

    /** 字典项取值的文本形式，用于按文本提交给后端。 */
    val text: String
        get() = value?.toString()?.trim('"').orEmpty().ifBlank { name }
}
