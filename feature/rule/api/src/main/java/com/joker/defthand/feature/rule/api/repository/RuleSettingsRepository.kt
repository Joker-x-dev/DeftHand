package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.datastore.RuleSettingsStoreDataSource
import com.joker.defthand.feature.rule.api.model.RuleSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 规则设置本地存储仓库
 *
 * 代理 [RuleSettingsStoreDataSource]，向状态层暴露规则设置的读写入口，
 * 不暴露具体存储的 key 与序列化细节。
 *
 * @param ruleSettingsStoreDataSource 规则设置本地数据源
 * @author Joker.X
 */
@Singleton
class RuleSettingsRepository @Inject internal constructor(
    private val ruleSettingsStoreDataSource: RuleSettingsStoreDataSource,
) {

    /**
     * 保存规则设置
     *
     * @param settings 规则设置
     */
    suspend fun saveSettings(settings: RuleSettings) {
        ruleSettingsStoreDataSource.saveSettings(settings)
    }

    /**
     * 读取规则设置
     *
     * @return 已保存的规则设置，未保存或解析失败时返回 null
     */
    suspend fun getSettings(): RuleSettings? {
        return ruleSettingsStoreDataSource.getSettings()
    }

    /**
     * 保存累计触发次数
     *
     * @param count 累计触发次数
     */
    suspend fun saveActionCount(count: Long) {
        ruleSettingsStoreDataSource.saveActionCount(count)
    }

    /**
     * 读取累计触发次数
     *
     * @return 累计触发次数，未保存时返回 0
     */
    suspend fun getActionCount(): Long {
        return ruleSettingsStoreDataSource.getActionCount()
    }

    /**
     * 保存按应用屏蔽匹配的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveBlockMatchAppList(appIds: Set<String>) {
        ruleSettingsStoreDataSource.saveBlockMatchAppList(appIds)
    }

    /**
     * 读取按应用屏蔽匹配的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getBlockMatchAppList(): Set<String> {
        return ruleSettingsStoreDataSource.getBlockMatchAppList()
    }

    /**
     * 保存独立屏蔽无障碍的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveBlockA11yAppList(appIds: Set<String>) {
        ruleSettingsStoreDataSource.saveBlockA11yAppList(appIds)
    }

    /**
     * 读取独立屏蔽无障碍的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getBlockA11yAppList(): Set<String> {
        return ruleSettingsStoreDataSource.getBlockA11yAppList()
    }

    /**
     * 保存局部无障碍生效的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveA11yScopeAppList(appIds: Set<String>) {
        ruleSettingsStoreDataSource.saveA11yScopeAppList(appIds)
    }

    /**
     * 读取局部无障碍生效的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getA11yScopeAppList(): Set<String> {
        return ruleSettingsStoreDataSource.getA11yScopeAppList()
    }

    /**
     * 保存按页面禁用规则的页面键集合
     *
     * @param pageKeys 页面键集合
     */
    suspend fun saveDisabledPageList(pageKeys: Set<String>) {
        ruleSettingsStoreDataSource.saveDisabledPageList(pageKeys)
    }

    /**
     * 读取按页面禁用规则的页面键集合
     *
     * @return 页面键集合，未保存时返回空集合
     */
    suspend fun getDisabledPageList(): Set<String> {
        return ruleSettingsStoreDataSource.getDisabledPageList()
    }
}
