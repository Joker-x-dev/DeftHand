package com.joker.defthand.feature.record.api.datastore

import com.joker.defthand.feature.record.api.model.RecordCategory
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject
import kotlinx.serialization.json.Json

/**
 * 基于 MMKV 的录制宏数据源。
 *
 * 存储名与键名沿用历史实现，保证升级后用户已录制的宏不丢失。
 *
 * @author Joker.X
 */
class RecordMacroStoreDataSourceImpl @Inject constructor() : RecordMacroStoreDataSource {

    private companion object {
        const val STORE_NAME = "record_macro"

        const val KEY_MACROS = "macros"

        /** 宏数据解析失败时的原始内容备份键，避免脏数据被空列表覆盖后无法恢复。 */
        const val KEY_MACROS_BACKUP = "macros_backup"

        const val KEY_CATEGORIES = "categories"

        const val KEY_SELECTED_MACRO = "selected_macro"

        const val KEY_SERVICE_ENABLED = "service_enabled"

        const val KEY_KEYS_VISIBLE = "keys_visible"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    /** 最近一次读取宏列表是否因解析失败而不可读。 */
    @Volatile
    private var macrosUnreadable = false

    override suspend fun readMacros(): List<RecordMacro> {
        val raw = kv.getString(KEY_MACROS, null)
        val decoded = decode<List<RecordMacro>>(raw)
        if (decoded == null && !raw.isNullOrEmpty()) {
            // 解析失败：先备份原始内容，调用方据此跳过写入，避免脏数据被空列表覆盖。
            kv.putString(KEY_MACROS_BACKUP, raw)
            AppLogger.e("录制宏数据解析失败，已备份原始内容")
        }
        macrosUnreadable = decoded == null && !raw.isNullOrEmpty()
        return decoded ?: emptyList()
    }

    override suspend fun writeMacros(macros: List<RecordMacro>) {
        // 原数据解析失败且当前要写入空列表时跳过，避免把用户已录的宏清空。
        if (macrosUnreadable && macros.isEmpty()) {
            AppLogger.e("跳过写入空宏列表：本地数据未成功读取")
            return
        }
        kv.putString(KEY_MACROS, json.encodeToString(macros))
    }

    override suspend fun readCategories(): List<RecordCategory> =
        decode(kv.getString(KEY_CATEGORIES, null)) ?: emptyList()

    override suspend fun writeCategories(categories: List<RecordCategory>) {
        kv.putString(KEY_CATEGORIES, json.encodeToString(categories))
    }

    override suspend fun readSelectedMacroId(): String? = kv.getString(KEY_SELECTED_MACRO, null)

    override suspend fun writeSelectedMacroId(id: String?) {
        kv.putString(KEY_SELECTED_MACRO, id)
    }

    override suspend fun readServiceEnabled(): Boolean = kv.decodeBool(KEY_SERVICE_ENABLED, false)

    override suspend fun writeServiceEnabled(enabled: Boolean) {
        kv.encode(KEY_SERVICE_ENABLED, enabled)
    }

    override suspend fun readKeysVisible(): Boolean = kv.decodeBool(KEY_KEYS_VISIBLE, true)

    override suspend fun writeKeysVisible(visible: Boolean) {
        kv.encode(KEY_KEYS_VISIBLE, visible)
    }

    /**
     * 解析 JSON 文本。
     *
     * @param raw JSON 文本
     * @return 解析结果，文本为空或解析失败时为 null
     * @author Joker.X
     */
    private inline fun <reified T> decode(raw: String?): T? =
        raw?.let { runCatching { json.decodeFromString<T>(it) }.onFailure { error ->
            AppLogger.e("录制宏配置解析失败", error)
        }.getOrNull() }
}
