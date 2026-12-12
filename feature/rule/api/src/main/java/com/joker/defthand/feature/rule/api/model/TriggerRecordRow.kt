package com.joker.defthand.feature.rule.api.model

/**
 * 触发记录展示行
 *
 * 记录只保存定位信息，名称在展示时从订阅正文与应用列表解析，避免订阅更新后留下过期文案。
 *
 * @param id 记录主键
 * @param subsId 所属订阅 ID
 * @param groupKey 规则组键
 * @param global 是否为全局规则组
 * @param appId 应用包名
 * @param appName 应用名称
 * @param groupName 规则组名称
 * @param ruleName 规则名称，规则已被删除时为空
 * @param ctime 触发时间
 * @author Joker.X
 */
data class TriggerRecordRow(
    val id: Int,
    val subsId: Long,
    val groupKey: Int,
    val global: Boolean,
    val appId: String,
    val appName: String,
    val groupName: String,
    val ruleName: String?,
    val ctime: Long,
)
