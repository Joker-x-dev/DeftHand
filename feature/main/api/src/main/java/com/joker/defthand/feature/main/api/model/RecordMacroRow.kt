package com.joker.defthand.feature.main.api.model

/**
 * 录制首页宏条目。
 *
 * 把宏实体转换为可直接渲染的一行数据：步数与回放时长在 ViewModel 中按步骤序列算出，
 * 页面只负责拼接文案，不再遍历步骤集合。
 *
 * @param id 宏标识
 * @param name 宏名称
 * @param categoryId 所属分类标识
 * @param categoryName 所属分类展示名，分类缺失时为空，由页面回退为「全部」
 * @param stepCount 操作步骤数
 * @param durationSeconds 宏回放总时长（秒），按各步骤手势时长与等待时长累加
 * @param enabled 宏是否启用，启用后显示悬浮按键
 * @author Joker.X
 */
data class RecordMacroRow(
    val id: String,
    val name: String,
    val categoryId: String,
    val categoryName: String? = null,
    val stepCount: Int = 0,
    val durationSeconds: Int = 0,
    val enabled: Boolean = false,
)
