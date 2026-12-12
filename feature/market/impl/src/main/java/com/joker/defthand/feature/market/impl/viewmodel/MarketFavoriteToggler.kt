package com.joker.defthand.feature.market.impl.viewmodel

import com.joker.defthand.feature.market.api.R
import com.joker.defthand.feature.auth.api.repository.AuthStoreRepository
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketFavoriteData
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.core.network.exception.LoginRequiredException
import com.joker.defthand.core.state.AppSnackbar
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案收藏切换器。
 *
 * 收藏切换按「未登录跳登录 → 本地乐观更新 → 服务端结果覆盖 → 失败回滚」执行，
 * 同一方案在请求返回前的重复点击被忽略，避免连点造成收藏状态反复变化。
 *
 * @param marketRepository 方案市场仓库
 * @param authStoreRepository 用户认证本地存储仓库
 * @author Joker.X
 */
class MarketFavoriteToggler @Inject constructor(
    private val marketRepository: MarketRepository,
    private val authStoreRepository: AuthStoreRepository,
) {

    /** 正在切换收藏的方案 ID。 */
    private val pendingPlanIds = mutableSetOf<Long>()

    /**
     * 切换方案收藏状态。
     *
     * @param mode 方案类型
     * @param plan 方案当前数据
     * @param onStateChange 收藏状态变更回调，参数为收藏状态与收藏数；乐观更新、服务端确认与失败回滚都通过该回调下发
     * @return 服务端确认后的收藏数据；未登录、重复点击或请求失败时返回 null
     * @author Joker.X
     */
    suspend fun toggle(
        mode: MarketMode,
        plan: MarketPlan,
        onStateChange: (favorited: Boolean, favoriteCount: Int) -> Unit,
    ): MarketFavoriteData? {
        if (!pendingPlanIds.add(plan.id)) return null
        try {
            // 收藏接口需要登录态，未登录时直接引导登录，不发送无效请求。
            if (!authStoreRepository.isLoggedIn()) {
                AppSnackbar.show(CoreRes.string.please_login)
                AuthNavigator.toLogin()
                return null
            }
            val target = !plan.favorited
            // 收藏数随切换方向增减，向下限 0 收敛避免出现负数。
            val optimisticCount = (plan.favoriteCount + if (target) 1 else -1).coerceAtLeast(0)
            onStateChange(target, optimisticCount)
            val response = marketRepository.favoriteToggle(mode, plan.id).first()
            val data = response.data
            if (response.isSucceeded && data != null) {
                onStateChange(data.favorited, data.favoriteCount)
                return data
            }
            onStateChange(plan.favorited, plan.favoriteCount)
            AppSnackbar.show(response.message ?: AppSnackbar.resolveString(MarketRes.string.market_fav_failed))
            return null
        } catch (e: CancellationException) {
            // 页面退出导致的取消不提示失败，但仍回滚本地乐观状态。
            onStateChange(plan.favorited, plan.favoriteCount)
            throw e
        } catch (e: Exception) {
            onStateChange(plan.favorited, plan.favoriteCount)
            // 请求期间登录态失效时交由认证异常统一处理，引导用户重新登录。
            if (e is LoginRequiredException) {
                AuthNavigator.toLogin()
            }
            AppSnackbar.show(e.message ?: AppSnackbar.resolveString(MarketRes.string.market_fav_failed))
            return null
        } finally {
            pendingPlanIds.remove(plan.id)
        }
    }
}
