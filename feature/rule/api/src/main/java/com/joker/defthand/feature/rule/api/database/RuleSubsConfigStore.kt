package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import kotlinx.coroutines.flow.Flow

/**
 * 订阅配置快照。
 *
 * 规则引擎按订阅维度计算生效规则，需要一次性读取订阅索引与四张配置表，
 * 因此以单个快照对象作为一致性边界。
 *
 * @param subsItems 订阅索引列表
 * @param appConfigs 应用启用配置
 * @param categoryConfigs 类别启用配置
 * @param appGroupConfigs 应用规则组配置
 * @param globalGroupConfigs 全局规则组配置
 * @author Joker.X
 */
data class RuleSubsConfigSnapshot(
    val subsItems: List<RuleSubsItemEntity> = emptyList(),
    val appConfigs: List<RuleSubsAppConfigEntity> = emptyList(),
    val categoryConfigs: List<RuleSubsCategoryConfigEntity> = emptyList(),
    val appGroupConfigs: List<RuleSubsAppGroupConfigEntity> = emptyList(),
    val globalGroupConfigs: List<RuleSubsGlobalGroupConfigEntity> = emptyList(),
)

/**
 * 订阅配置聚合数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface RuleSubsConfigStore {

    /**
     * 观察订阅配置快照，任一表变化都会重新发出。
     *
     * @return 配置快照 Flow
     * @author Joker.X
     */
    fun observe(): Flow<RuleSubsConfigSnapshot>

    /**
     * 读取一次配置快照。
     *
     * @return 配置快照
     * @author Joker.X
     */
    suspend fun capture(): RuleSubsConfigSnapshot

    /**
     * 更新订阅启用状态。
     *
     * @param id 订阅 ID
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun updateSubsEnable(id: Long, enable: Boolean)

    /**
     * 更新订阅自动更新状态。
     *
     * @param id 订阅 ID
     * @param enableUpdate 是否允许自动更新
     * @author Joker.X
     */
    suspend fun updateSubsEnableUpdate(id: Long, enableUpdate: Boolean)

    /**
     * 更新应用启用配置。
     *
     * @param subsId 订阅 ID
     * @param appId 应用包名
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun updateAppConfig(subsId: Long, appId: String, enable: Boolean)

    /**
     * 更新类别启用配置。
     *
     * @param subsId 订阅 ID
     * @param categoryKey 类别键
     * @param enable 是否启用，null 表示跟随类别默认值
     * @author Joker.X
     */
    suspend fun updateCategoryConfig(subsId: Long, categoryKey: Int, enable: Boolean?)

    /**
     * 更新应用规则组配置。
     *
     * @param subsId 订阅 ID
     * @param appId 应用包名
     * @param groupKey 规则组键
     * @param transform 基于现有配置的变换
     * @author Joker.X
     */
    suspend fun updateAppGroupConfig(
        subsId: Long,
        appId: String,
        groupKey: Int,
        transform: (RuleSubsAppGroupConfigEntity) -> RuleSubsAppGroupConfigEntity,
    )

    /**
     * 更新全局规则组配置。
     *
     * @param subsId 订阅 ID
     * @param groupKey 规则组键
     * @param transform 基于现有配置的变换
     * @author Joker.X
     */
    suspend fun updateGlobalGroupConfig(
        subsId: Long,
        groupKey: Int,
        transform: (RuleSubsGlobalGroupConfigEntity) -> RuleSubsGlobalGroupConfigEntity,
    )

    /**
     * 清理订阅中已不存在的规则组配置。
     *
     * @param subsId 订阅 ID
     * @param appGroupKeys 应用包名到现存规则组键集合的映射
     * @param globalGroupKeys 现存全局规则组键集合
     * @author Joker.X
     */
    suspend fun cleanupObsoleteConfigs(
        subsId: Long,
        appGroupKeys: Map<String, Set<Int>>,
        globalGroupKeys: Set<Int>,
    )

    /**
     * 删除订阅关联的全部配置。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    suspend fun deleteBySubsId(subsId: Long)
}
