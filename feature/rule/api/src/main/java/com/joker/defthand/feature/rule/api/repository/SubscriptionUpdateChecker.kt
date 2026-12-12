package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.network.SubscriptionManifestNetworkDataSource
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 订阅更新检查结果。
 *
 * @author Joker.X
 */
sealed interface SubsUpdateResult {
    /** 订阅名称。 */
    val name: String

    /**
     * 有新版本可用。
     *
     * @param name 订阅名称
     * @param subscriptionId 本地订阅 ID，应用更新时用于定位写回目标
     * @param fromVersion 当前版本
     * @param toVersion 远程版本
     * @param remote 远程订阅内容
     */
    data class Available(
        override val name: String,
        val subscriptionId: Long,
        val fromVersion: Int,
        val toVersion: Int,
        val remote: RawSubscription,
    ) : SubsUpdateResult

    /**
     * 已是最新版本。
     *
     * @param name 订阅名称
     */
    data class UpToDate(override val name: String) : SubsUpdateResult

    /**
     * 检查失败。
     *
     * @param name 订阅名称
     * @param detail 失败原因
     */
    data class Failed(override val name: String, val detail: String?) : SubsUpdateResult

    /**
     * 跳过：没有可用的更新地址，或订阅未开启更新。
     *
     * @param name 订阅名称
     */
    data class Skipped(override val name: String) : SubsUpdateResult
}

/**
 * 订阅更新检查器。
 *
 * 按订阅自带的 `checkUpdateUrl` 拉取远程正文并与本地版本号比较。相对地址会基于订阅的
 * 来源地址解析。更新地址由用户提供，因此走外部端点数据源，不经本应用的鉴权链路。
 *
 * @param subscriptionRepository 订阅仓库
 * @param subscriptionManifestNetworkDataSource 订阅更新正文数据源
 * @author Joker.X
 */
@Singleton
class SubscriptionUpdateChecker @Inject internal constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val subscriptionManifestNetworkDataSource: SubscriptionManifestNetworkDataSource,
) {

    /**
     * 检查全部已启用且开启更新的订阅。
     *
     * @return 每个订阅的检查结果
     * @author Joker.X
     */
    suspend fun checkAll(): List<SubsUpdateResult> = withContext(Dispatchers.IO) {
        subscriptionRepository.getSubsEntries().mapNotNull { entry ->
            val subscription = entry.subscription ?: return@mapNotNull null
            if (!entry.subsItem.enable || !entry.subsItem.enableUpdate) return@mapNotNull null
            checkOne(entry, subscription)
        }
    }

    /**
     * 检查单个订阅。
     *
     * 订阅不存在、未启用或未开启更新时返回 null，由调用方给出对应提示。
     *
     * @param id 订阅 ID
     * @return 检查结果，无法检查时返回 null
     * @author Joker.X
     */
    suspend fun checkOne(id: Long): SubsUpdateResult? = withContext(Dispatchers.IO) {
        val entry = subscriptionRepository.getSubsEntries().firstOrNull { it.subsItem.id == id }
            ?: return@withContext null
        val subscription = entry.subscription ?: return@withContext null
        if (!entry.subsItem.enable || !entry.subsItem.enableUpdate) return@withContext null
        checkOne(entry, subscription)
    }

    /**
     * 应用远程订阅内容。
     *
     * 远程正文按本地订阅 ID 写回，避免订阅实体 ID 与正文 ID 不一致（例如从市场下载后另存）
     * 时写到另一条订阅上；订阅的来源地址与版本检查地址沿用本地取值，保证后续检查更新
     * 仍然指向同一个来源。
     *
     * @param subscriptionId 本地订阅 ID
     * @param remote 远程订阅
     * @return 是否写入成功
     * @author Joker.X
     */
    suspend fun apply(subscriptionId: Long, remote: RawSubscription): Boolean =
        withContext(Dispatchers.IO) {
            val local = subscriptionRepository.getSubscription(subscriptionId)
                ?: return@withContext false
            val merged = remote.copy(
                id = subscriptionId,
                // 更新入口由本地来源决定，避免远端正文丢失或改写地址后无法继续检查更新。
                updateUrl = local.updateUrl?.takeIf { it.isNotBlank() } ?: remote.updateUrl,
                checkUpdateUrl = local.checkUpdateUrl?.takeIf { it.isNotBlank() }
                    ?: remote.checkUpdateUrl,
            )
            subscriptionRepository.updateSubscription(merged) is SubscriptionImportResult.Success
        }

    /**
     * 检查单个订阅。
     *
     * @param entry 订阅组合项
     * @param subscription 本地订阅内容
     * @return 检查结果
     * @author Joker.X
     */
    private suspend fun checkOne(
        entry: RuleSubsViewEntry,
        subscription: RawSubscription,
    ): SubsUpdateResult {
        val url = resolveUpdateUrl(subscription.checkUpdateUrl, entry.subsItem.updateUrl)
            ?: return SubsUpdateResult.Skipped(subscription.name)
        val text = runCatching { subscriptionManifestNetworkDataSource.fetchManifest(url) }
            .getOrElse { return SubsUpdateResult.Failed(subscription.name, it.message) }
        val remote = runCatching { RawSubscription.parse(text) }
            .getOrElse { return SubsUpdateResult.Failed(subscription.name, it.message) }
        return if (remote.version > subscription.version) {
            SubsUpdateResult.Available(
                name = subscription.name,
                subscriptionId = entry.subsItem.id,
                fromVersion = subscription.version,
                toVersion = remote.version,
                remote = remote,
            )
        } else {
            SubsUpdateResult.UpToDate(subscription.name)
        }
    }

    /**
     * 解析更新地址。
     *
     * 绝对地址直接使用；相对地址基于订阅来源地址解析，来源缺失时视为不可检查。
     *
     * @param checkUpdateUrl 订阅声明的检查地址
     * @param sourceUrl 订阅来源地址
     * @return 可用的绝对地址，无法解析时返回 null
     * @author Joker.X
     */
    private fun resolveUpdateUrl(checkUpdateUrl: String?, sourceUrl: String?): String? {
        if (checkUpdateUrl.isNullOrBlank()) return null
        return runCatching {
            if (URI(checkUpdateUrl).isAbsolute) {
                checkUpdateUrl
            } else {
                URI(sourceUrl ?: return null).resolve(checkUpdateUrl).toString()
            }
        }.getOrNull()
    }
}
