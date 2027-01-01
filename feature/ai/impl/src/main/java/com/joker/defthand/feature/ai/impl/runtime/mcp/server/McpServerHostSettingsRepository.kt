package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.content.Context
import android.content.SharedPreferences
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 本地 MCP 服务配置与访问令牌的仓库。
 *
 * 服务配置保存在应用私有偏好；访问令牌经 Keystore 密文存储并缓存于内存，避免每个请求重复解密。
 * 写入先落盘再更新内存状态，读取失败时保留默认值。
 *
 * @param context 应用上下文
 * @param tokenStore 访问令牌密文存储
 * @author Joker.X
 */
@Singleton
internal class McpServerHostSettingsRepository @Inject constructor(
    @param:ApplicationContext context: Context,
    private val tokenStore: McpServerTokenStore,
) {

    /** 服务配置偏好。 */
    private val preferences: SharedPreferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /** 内存中的配置状态源。 */
    private val mutableSettings = MutableStateFlow(readSettings())

    /** 对外暴露的只读服务配置。 */
    val settings: StateFlow<McpServerHostSettings> = mutableSettings.asStateFlow()

    /** 内存缓存的明文访问令牌。 */
    @Volatile
    private var cachedToken: String? = null

    /**
     * 按转换函数更新配置并持久化。
     *
     * @param transform 旧配置到新配置的转换
     * @return 生效后的配置
     */
    @Synchronized
    fun update(transform: (McpServerHostSettings) -> McpServerHostSettings): McpServerHostSettings {
        val next = transform(mutableSettings.value)
        preferences.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putBoolean(KEY_LAN, next.lanEnabled)
            .putInt(KEY_PORT, next.port)
            .putStringSet(KEY_TIERS, next.tiers.mapTo(mutableSetOf()) { it.wireValue })
            .putBoolean(KEY_ALLOW_ROOT, next.allowRoot)
            .putBoolean(KEY_ALLOW_SHELL, next.allowShell)
            .putBoolean(KEY_CONFIRM, next.confirmSensitive)
            .apply()
        mutableSettings.value = next
        return next
    }

    /**
     * 读取当前访问令牌；尚未生成或密文无法解密时生成新令牌并加密保存。
     *
     * @return 明文访问令牌
     */
    @Synchronized
    fun token(): String {
        cachedToken?.let { return it }
        val stored = tokenStore.readToken()?.takeIf { it.startsWith(TOKEN_PREFIX) }
        val token = stored ?: McpServerTokens.generate().also { fresh ->
            if (!tokenStore.writeToken(fresh)) {
                AppLogger.d("本地 MCP 令牌无法写入密文存储")
            }
        }
        cachedToken = token
        return token
    }

    /**
     * 立即重新生成访问令牌，旧令牌随即失效。
     *
     * @return 新的明文访问令牌
     */
    @Synchronized
    fun regenerateToken(): String {
        val token = McpServerTokens.generate()
        if (!tokenStore.writeToken(token)) {
            AppLogger.d("本地 MCP 新令牌无法写入密文存储")
        }
        cachedToken = token
        return token
    }

    /** 读取内存缓存的有效令牌，供请求鉴权使用，不触发磁盘或 Keystore 访问。 */
    fun cachedToken(): String? = cachedToken

    /** 读取已持久化的服务配置，缺失或非法取值回落为默认值。 */
    private fun readSettings(): McpServerHostSettings {
        val defaults = McpServerHostSettings()
        val storedTiers = preferences.getStringSet(KEY_TIERS, null)
        val tiers = storedTiers?.mapNotNullTo(linkedSetOf()) { McpExposureTier.fromWireValue(it) } ?: defaults.tiers
        return runCatching {
            McpServerHostSettings(
                enabled = preferences.getBoolean(KEY_ENABLED, defaults.enabled),
                lanEnabled = preferences.getBoolean(KEY_LAN, defaults.lanEnabled),
                port = preferences.getInt(KEY_PORT, defaults.port).takeIf { it in 1024..65535 } ?: defaults.port,
                tiers = tiers,
                allowRoot = preferences.getBoolean(KEY_ALLOW_ROOT, defaults.allowRoot),
                allowShell = preferences.getBoolean(KEY_ALLOW_SHELL, defaults.allowShell),
                confirmSensitive = preferences.getBoolean(KEY_CONFIRM, defaults.confirmSensitive),
            )
        }.getOrDefault(defaults)
    }

    private companion object {
        /** 服务配置偏好文件名。 */
        const val PREFERENCES_NAME = "defthand_mcp_server"
        /** 服务总开关键。 */
        const val KEY_ENABLED = "enabled"
        /** 局域网开关键。 */
        const val KEY_LAN = "lan_enabled"
        /** 首选端口键。 */
        const val KEY_PORT = "port"
        /** 开放分级集合键。 */
        const val KEY_TIERS = "tiers"
        /** Root 开关键。 */
        const val KEY_ALLOW_ROOT = "allow_root"
        /** 外部 Shell 权限开关。 */
        const val KEY_ALLOW_SHELL = "allow_shell"
        /** 敏感确认开关键。 */
        const val KEY_CONFIRM = "confirm_sensitive"
        /** 令牌前缀，用于识别本服务生成的令牌。 */
        const val TOKEN_PREFIX = "dh_"
    }
}
