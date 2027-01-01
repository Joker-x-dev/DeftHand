package com.joker.defthand.feature.rule.api.datastore

import com.joker.defthand.feature.rule.api.model.RuleSettings
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject
import kotlinx.serialization.json.Json

/**
 * 基于 MMKV 的规则设置本地数据源
 *
 * 使用独立 MMKV 实例保存规则设置相关的键值：设置本身序列化为 JSON 字符串，
 * 列表类数据使用字符串集，计数使用长整型。
 *
 * @author Joker.X
 */
class RuleSettingsStoreDataSourceImpl @Inject constructor() : RuleSettingsStoreDataSource {

    private companion object {
        const val STORE_NAME = "rule_settings"
        const val KEY_SETTINGS = "settings"
        const val KEY_ACTION_COUNT = "action_count"
        const val KEY_BLOCK_MATCH_APP_LIST = "block_match_app_list"
        const val KEY_BLOCK_A11Y_APP_LIST = "block_a11y_app_list"
        const val KEY_A11Y_SCOPE_APP_LIST = "a11y_scope_app_list"
        const val KEY_DISABLED_PAGE_LIST = "disabled_page_list"
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** 依赖注入发生在平台启动前，首次实际读写时再取得已初始化的规则存储。 */
    private val store by lazy { MMKVUtils.getInstance(STORE_NAME) }

    override suspend fun saveSettings(settings: RuleSettings) {
        store.encode(KEY_SETTINGS, json.encodeToString(settings))
    }

    override suspend fun getSettings(): RuleSettings? {
        val text = store.decodeString(KEY_SETTINGS).orEmpty()
        if (text.isBlank()) return null
        return runCatching { json.decodeFromString<RuleSettings>(text) }.getOrNull()
    }

    override suspend fun saveActionCount(count: Long) {
        store.encode(KEY_ACTION_COUNT, count)
    }

    override suspend fun getActionCount(): Long = store.decodeLong(KEY_ACTION_COUNT, 0L)

    override suspend fun saveBlockMatchAppList(appIds: Set<String>) {
        store.encode(KEY_BLOCK_MATCH_APP_LIST, appIds)
    }

    override suspend fun getBlockMatchAppList(): Set<String> =
        store.decodeStringSet(KEY_BLOCK_MATCH_APP_LIST) ?: emptySet()

    override suspend fun saveBlockA11yAppList(appIds: Set<String>) {
        store.encode(KEY_BLOCK_A11Y_APP_LIST, appIds)
    }

    override suspend fun getBlockA11yAppList(): Set<String> =
        store.decodeStringSet(KEY_BLOCK_A11Y_APP_LIST) ?: emptySet()

    override suspend fun saveA11yScopeAppList(appIds: Set<String>) {
        store.encode(KEY_A11Y_SCOPE_APP_LIST, appIds)
    }

    override suspend fun getA11yScopeAppList(): Set<String> =
        store.decodeStringSet(KEY_A11Y_SCOPE_APP_LIST) ?: emptySet()

    override suspend fun saveDisabledPageList(pageKeys: Set<String>) {
        store.encode(KEY_DISABLED_PAGE_LIST, pageKeys)
    }

    override suspend fun getDisabledPageList(): Set<String> =
        store.decodeStringSet(KEY_DISABLED_PAGE_LIST) ?: emptySet()
}
