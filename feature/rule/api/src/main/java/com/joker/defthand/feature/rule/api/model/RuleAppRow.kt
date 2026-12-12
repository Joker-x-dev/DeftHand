package com.joker.defthand.feature.rule.api.model

/**
 * 应用列表中的单个应用。
 *
 * @param appId 应用包名
 * @param name 应用显示名称
 * @param summary 行说明，为空时按规则组数量或包名自动生成
 * @param globalGroups 适用于该应用的全局规则组数量
 * @param appGroups 该应用已启用的应用规则组数量
 * @param totalGroups 该应用在所有启用订阅中的规则组总数
 * @param enabledGroups 其中已启用的规则组数量
 * @param checked 应用是否启用
 * @param whitelisted 应用是否已加入应用白名单
 * @param isSystem 是否为系统应用
 * @param installed 应用是否已安装
 * @param mtime 应用最后更新时间
 * @author Joker.X
 */
data class RuleAppRow(
    val appId: String,
    val name: String,
    val summary: String? = null,
    val globalGroups: Int = 0,
    val appGroups: Int = 0,
    val totalGroups: Int = 0,
    val enabledGroups: Int = 0,
    val checked: Boolean = false,
    val whitelisted: Boolean = false,
    val isSystem: Boolean = false,
    val installed: Boolean = true,
    val mtime: Long = 0L,
)
