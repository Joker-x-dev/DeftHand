package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.database.RuleSubsConfigStore
import com.joker.defthand.feature.rule.api.model.ExcludeData
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy

/**
 * 规则组用户配置仓库。
 *
 * 规则生效状态由「用户配置 > 类别默认 > 规则组自带默认」三级决定，本仓库只负责读写用户配置，
 * 不参与生效决策；决策由 `RuleGroupPolicy` 与 `RuleSummaryBuilder` 完成。
 *
 * @param configStore 订阅配置聚合数据源
 * @author Joker.X
 */
@Singleton
class RuleConfigRepository @Inject internal constructor(
    private val configStore: RuleSubsConfigStore,
) {

    /**
     * 观察订阅内的类别启用配置。
     *
     * @param subscriptionId 订阅 ID
     * @return 类别键到用户设置值的映射，null 表示跟随默认值
     * @author Joker.X
     */
    fun observeCategoryConfigs(subscriptionId: Long): Flow<Map<Int, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.categoryConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { it.categoryKey to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察订阅内的应用启用配置。
     *
     * @param subscriptionId 订阅 ID
     * @return 应用包名到启用状态的映射，缺失表示跟随默认值
     * @author Joker.X
     */
    fun observeAppConfigs(subscriptionId: Long): Flow<Map<String, Boolean>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.appConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { it.appId to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察订阅内的应用规则组启用配置。
     *
     * @param subscriptionId 订阅 ID
     * @return 「应用包名 to 规则组键」到用户设置值的映射
     * @author Joker.X
     */
    fun observeAppGroupConfigs(subscriptionId: Long): Flow<Map<Pair<String, Int>, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.appGroupConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { (it.appId to it.groupKey) to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察订阅内的全局规则组启用配置。
     *
     * @param subscriptionId 订阅 ID
     * @return 规则组键到用户设置值的映射
     * @author Joker.X
     */
    fun observeGlobalGroupConfigs(subscriptionId: Long): Flow<Map<Int, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.globalGroupConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { it.groupKey to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察全部订阅的应用启用配置。
     *
     * 应用列表页需要跨订阅聚合同一个应用的启用状态，因此以「订阅 ID to 应用包名」为键。
     *
     * @return 应用配置映射
     * @author Joker.X
     */
    fun observeAllAppConfigs(): Flow<Map<Pair<Long, String>, Boolean>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.appConfigs.associate { (it.subsId to it.appId) to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察全部订阅的应用规则组启用配置。
     *
     * @return 规则组配置映射，键为「订阅 ID to 应用包名 to 规则组键」
     * @author Joker.X
     */
    fun observeAllAppGroupConfigs(): Flow<Map<Triple<Long, String, Int>, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.appGroupConfigs.associate {
                    Triple(it.subsId, it.appId, it.groupKey) to it.enable
                }
            }
            .distinctUntilChanged()

    /**
     * 观察全部订阅的类别启用配置。
     *
     * @return 类别配置映射，键为「订阅 ID to 类别键」
     * @author Joker.X
     */
    fun observeAllCategoryConfigs(): Flow<Map<Pair<Long, Int>, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.categoryConfigs.associate { (it.subsId to it.categoryKey) to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 观察全部订阅的全局规则组启用配置。
     *
     * @return 全局规则组配置映射，键为「订阅 ID to 规则组键」
     * @author Joker.X
     */
    fun observeAllGlobalGroupConfigs(): Flow<Map<Pair<Long, Int>, Boolean?>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.globalGroupConfigs.associate { (it.subsId to it.groupKey) to it.enable }
            }
            .distinctUntilChanged()

    /**
     * 设置类别启用状态。
     *
     * @param subscriptionId 订阅 ID
     * @param categoryKey 类别键
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun setCategoryEnabled(subscriptionId: Long, categoryKey: Int, enable: Boolean) {
        configStore.updateCategoryConfig(subscriptionId, categoryKey, enable)
    }

    /**
     * 设置应用启用状态。
     *
     * @param subscriptionId 订阅 ID
     * @param appId 应用包名
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun setAppEnabled(subscriptionId: Long, appId: String, enable: Boolean) {
        configStore.updateAppConfig(subscriptionId, appId, enable)
    }

    /**
     * 设置应用规则组启用状态。
     *
     * @param subscriptionId 订阅 ID
     * @param appId 应用包名
     * @param groupKey 规则组键
     * @param enable 是否启用，null 表示跟随订阅默认值
     * @author Joker.X
     */
    suspend fun setAppGroupEnabled(
        subscriptionId: Long,
        appId: String,
        groupKey: Int,
        enable: Boolean?,
    ) {
        configStore.updateAppGroupConfig(subscriptionId, appId, groupKey) {
            it.copy(enable = enable)
        }
    }

    /**
     * 设置全局规则组启用状态。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param enable 是否启用，null 表示跟随订阅默认值
     * @author Joker.X
     */
    suspend fun setGlobalGroupEnabled(subscriptionId: Long, groupKey: Int, enable: Boolean?) {
        configStore.updateGlobalGroupConfig(subscriptionId, groupKey) {
            it.copy(enable = enable)
        }
    }

    /**
     * 观察指定订阅下应用规则组的排除配置文本。
     *
     * @param subscriptionId 订阅 ID
     * @return 「应用包名 to 规则组键」到排除配置文本的映射
     * @author Joker.X
     */
    fun observeAppGroupExcludes(subscriptionId: Long): Flow<Map<Pair<String, Int>, String>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.appGroupConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { (it.appId to it.groupKey) to it.exclude }
            }
            .distinctUntilChanged()

    /**
     * 观察指定订阅下全局规则组的排除配置文本。
     *
     * @param subscriptionId 订阅 ID
     * @return 规则组键到排除配置文本的映射
     * @author Joker.X
     */
    fun observeGlobalGroupExcludes(subscriptionId: Long): Flow<Map<Int, String>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.globalGroupConfigs
                    .filter { it.subsId == subscriptionId }
                    .associate { it.groupKey to it.exclude }
            }
            .distinctUntilChanged()

    /**
     * 观察全部订阅下全局规则组的排除配置文本。
     *
     * 应用配置页需要按应用解析全局规则组的开关覆盖，跨订阅一次取全量排除配置。
     *
     * @return 「订阅 ID to 规则组键」到排除配置文本的映射
     * @author Joker.X
     */
    fun observeAllGlobalGroupExcludes(): Flow<Map<Pair<Long, Int>, String>> =
        configStore.observe()
            .map { snapshot ->
                snapshot.globalGroupConfigs.associate { (it.subsId to it.groupKey) to it.exclude }
            }
            .distinctUntilChanged()

    /**
     * 设置全局规则组在指定应用内的启用覆盖。
     *
     * 与应用规则组不同，全局规则组在应用页内的开关写入的是排除配置里的按应用覆盖，
     * 不改动规则组总开关；`null` 表示清除覆盖、跟随规则组默认适用性。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param appId 应用包名
     * @param enable 是否在该应用内启用，null 表示跟随默认
     * @author Joker.X
     */
    suspend fun setGlobalGroupAppOverride(
        subscriptionId: Long,
        groupKey: Int,
        appId: String,
        enable: Boolean?,
    ) {
        configStore.updateGlobalGroupConfig(subscriptionId, groupKey) { current ->
            val data = ExcludeData.parse(current.exclude)
            val nextAppIds = data.appIds.toMutableMap().apply {
                if (enable == null) remove(appId) else this[appId] = !enable
            }
            current.copy(exclude = data.copy(appIds = nextAppIds).stringify())
        }
    }

    /**
     * 写入应用规则组的排除配置文本。
     *
     * @param subscriptionId 订阅 ID
     * @param appId 应用包名
     * @param groupKey 规则组键
     * @param exclude 排除配置文本
     * @author Joker.X
     */
    suspend fun setAppGroupExclude(
        subscriptionId: Long,
        appId: String,
        groupKey: Int,
        exclude: String,
    ) {
        configStore.updateAppGroupConfig(subscriptionId, appId, groupKey) {
            it.copy(exclude = exclude)
        }
    }

    /**
     * 写入全局规则组的排除配置文本。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param exclude 排除配置文本
     * @author Joker.X
     */
    suspend fun setGlobalGroupExclude(subscriptionId: Long, groupKey: Int, exclude: String) {
        configStore.updateGlobalGroupConfig(subscriptionId, groupKey) {
            it.copy(exclude = exclude)
        }
    }
}
