package com.joker.defthand.core.datastore.datasource.settings

import com.joker.defthand.core.state.AppSettingsUiState

/**
 * 应用设置本地数据源
 */
interface AppSettingsStoreDataSource {
    /**
     * 保存应用设置
     *
     * @param settings 应用设置状态
    */
    suspend fun saveSettings(settings: AppSettingsUiState)

    /**
     * 读取应用设置
     *
     * @return 已保存的应用设置，未保存或解析失败时返回 null
    */
    suspend fun getSettings(): AppSettingsUiState?

    /**
     * 保存应用规则白名单
     *
     * 白名单随应用数量增长，体积远大于其它设置项，单独存储可避免
     * 单个键损坏时影响全部设置，也让写入内容保持定长集合类型。
     *
     * @param packages 白名单应用包名集合
     */
    suspend fun saveWhiteList(packages: Set<String>)

    /**
     * 读取应用规则白名单
     *
     * @return 白名单应用包名集合，未保存时返回空集合
     */
    suspend fun getWhiteList(): Set<String>
}
