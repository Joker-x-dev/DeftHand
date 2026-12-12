package com.joker.defthand.feature.rule.api.datastore

import com.joker.defthand.feature.rule.api.model.RuleSettings

/**
 * 规则设置本地数据源
 *
 * 只负责规则设置相关的键值持久化：管理领域 key、JSON 编解码与默认值，
 * 不持有进程内状态，也不处理业务规则。
 *
 * @author Joker.X
 */
interface RuleSettingsStoreDataSource {

    /**
     * 保存规则设置
     *
     * @param settings 规则设置
     */
    suspend fun saveSettings(settings: RuleSettings)

    /**
     * 读取规则设置
     *
     * @return 已保存的规则设置，未保存或解析失败时返回 null
     */
    suspend fun getSettings(): RuleSettings?

    /**
     * 保存累计触发次数
     *
     * @param count 累计触发次数
     */
    suspend fun saveActionCount(count: Long)

    /**
     * 读取累计触发次数
     *
     * @return 累计触发次数，未保存时返回 0
     */
    suspend fun getActionCount(): Long

    /**
     * 保存按应用屏蔽匹配的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveBlockMatchAppList(appIds: Set<String>)

    /**
     * 读取按应用屏蔽匹配的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getBlockMatchAppList(): Set<String>

    /**
     * 保存独立屏蔽无障碍的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveBlockA11yAppList(appIds: Set<String>)

    /**
     * 读取独立屏蔽无障碍的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getBlockA11yAppList(): Set<String>

    /**
     * 保存局部无障碍生效的包名集合
     *
     * @param appIds 包名集合
     */
    suspend fun saveA11yScopeAppList(appIds: Set<String>)

    /**
     * 读取局部无障碍生效的包名集合
     *
     * @return 包名集合，未保存时返回空集合
     */
    suspend fun getA11yScopeAppList(): Set<String>

    /**
     * 保存按页面禁用规则的页面键集合
     *
     * @param pageKeys 页面键集合
     */
    suspend fun saveDisabledPageList(pageKeys: Set<String>)

    /**
     * 读取按页面禁用规则的页面键集合
     *
     * @return 页面键集合，未保存时返回空集合
     */
    suspend fun getDisabledPageList(): Set<String>
}
