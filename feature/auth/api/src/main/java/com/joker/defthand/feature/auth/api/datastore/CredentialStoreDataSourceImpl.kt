package com.joker.defthand.feature.auth.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject

/**
 * 基于 MMKV 的登录凭证数据源。
 *
 * 独立存储 `credential_prefs`，与默认存储分离。首次读取时会做一次历史数据迁移：
 * 改造前「记住账号密码」写在默认存储的 `saved_email` / `saved_password` 键上，
 * 这里读取旧值并清除旧键，避免用户升级后需要重新输入。
 *
 * 迁移放在首次读取而不是构造期：Hilt 在 `Application.onCreate` 的 `super` 阶段就可能构造
 * 单例，而那时 MMKV 尚未初始化，构造期访问存储会抛异常。
 *
 * @author Joker.X
 */
class CredentialStoreDataSourceImpl @Inject constructor() : CredentialStoreDataSource {

    private companion object {
        const val STORE_NAME = "credential_prefs"

        const val KEY_ACCOUNT = "remembered_account"

        const val KEY_PASSWORD = "remembered_password"

        /** 改造前写在默认存储上的旧键，仅用于一次性迁移。 */
        const val LEGACY_KEY_ACCOUNT = "saved_email"

        const val LEGACY_KEY_PASSWORD = "saved_password"
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    /** 历史数据是否已迁移，避免每次读取都重复探测旧键。 */
    @Volatile
    private var migrated = false

    override suspend fun readRememberedAccount(): String {
        migrateLegacyIfNeeded()
        return kv.decodeString(KEY_ACCOUNT, "").orEmpty()
    }

    override suspend fun readRememberedPassword(): String {
        migrateLegacyIfNeeded()
        return kv.decodeString(KEY_PASSWORD, "").orEmpty()
    }

    override suspend fun saveRememberedAccount(account: String) {
        migrated = true
        kv.encode(KEY_ACCOUNT, account)
    }

    override suspend fun saveRememberedPassword(password: String) {
        migrated = true
        kv.encode(KEY_PASSWORD, password)
    }

    /**
     * 把默认存储上的历史账号密码迁移到独立存储。
     *
     * 仅在独立存储尚无账号时写入一次，迁移后清除默认存储上的旧键。
     *
     * @author Joker.X
     */
    private fun migrateLegacyIfNeeded() {
        if (migrated) return
        migrated = true
        if (!kv.decodeString(KEY_ACCOUNT, "").isNullOrEmpty()) return
        val legacyAccount = MMKVUtils.getString(LEGACY_KEY_ACCOUNT, "")
        if (legacyAccount.isEmpty()) return
        kv.encode(KEY_ACCOUNT, legacyAccount)
        kv.encode(KEY_PASSWORD, MMKVUtils.getString(LEGACY_KEY_PASSWORD, ""))
        // 旧键留在默认存储里没有意义，迁移完成即清除。
        MMKVUtils.remove(LEGACY_KEY_ACCOUNT)
        MMKVUtils.remove(LEGACY_KEY_PASSWORD)
    }
}
