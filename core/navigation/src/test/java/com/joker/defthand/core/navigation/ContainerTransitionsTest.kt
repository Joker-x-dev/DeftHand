package com.joker.defthand.core.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.network.interceptor.AuthGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 使用真实导航控制器验证容器来源与栈操作、拦截和显式转场之间的关系。 */
class ContainerTransitionsTest {
    /** 测试用业务路由。 */
    private enum class Page : NavKey {
        Home, Detail, Protected, Login
    }

    /** 固定为未登录，禁止测试触发真实认证操作。 */
    private object Guest : AuthGateway {
        /** 未登录状态。 */
        override val isLoggedIn = MutableStateFlow(false)

        /** 登录由路由拦截器处理。 */
        override fun toLogin() = error("不应请求认证")

        /** 无刷新令牌。 */
        override suspend fun getRefreshToken(): String? = null

        /** 拒绝刷新。 */
        override suspend fun refreshAccessToken(refreshToken: String) = false

        /** 不允许访问真实账户。 */
        override suspend fun logout() = error("不应执行登出")
    }

    /** 仅受保护页触发登录拦截。 */
    private object Policy : RouteLoginPolicy {
        /** 校验测试路由的登录要求。 */
        override fun requiresLogin(route: NavKey) = route == Page.Protected

        /** 返回登录页。 */
        override fun loginRoute() = Page.Login
    }

    /** 原始回退栈。 */
    private val stack = NavBackStack<NavKey>(Page.Home)

    /** 与显示层共享的来源。 */
    private val transitions = ContainerTransitions()

    /** 使用生产控制器执行测试导航。 */
    private val navigator = AppNavigator(Guest, Policy).apply {
        attachController(createBackStackNavigationController(stack, this, transitions))
    }

    /** 同一路由在不同栈位置独立匹配，复用位置时不能继承旧来源。 */
    @Test
    fun sourceBelongsToPushInsteadOfRoute() {
        transitions.dispatch("first") { navigator.navigateTo(Page.Detail) }
        transitions.dispatch("second") { navigator.navigateTo(Page.Detail) }
        assertEquals("first", transitions.page(1, stack[1]).source)
        assertEquals("second", transitions.page(2, stack[2]).source)
        navigator.navigateBack()
        navigator.navigateTo(Page.Detail)
        assertNull(transitions.page(2, stack[2]).source)
        navigator.navigateBackTo(Page.Home)
        navigator.navigateTo(Page.Detail)
        assertNull(transitions.page(1, stack[1]).source)
    }

    /** 容器点击保持同步，连续点击不重复入栈，返回后可重新点击。 */
    @Test
    fun singleTapAndRepeatedTap() {
        repeat(2) { transitions.dispatch("row") { navigator.navigateTo(Page.Detail) } }
        assertEquals(2, stack.size)
        val entry = NavEntry<NavKey>(Page.Detail, contentKey = "detail") {}
        val decorated = transitions.page(1, stack.last()).decorate(entry)
        assertEquals(entry.contentKey, decorated.contentKey)
        assertEquals(AppPageTransition.ContainerTransform.metadata("row"), decorated.metadata)
        navigator.navigateBack()
        transitions.dispatch("row") { navigator.navigateTo(Page.Detail) }
        assertEquals(2, stack.size)
    }

    /** 取消、失败、拦截和替换栈均不能把来源带到其他页面。 */
    @Test
    fun unrelatedNavigationRemainsDefault() {
        transitions.dispatch("cancel") {}
        assertFailsWith<IllegalStateException> { transitions.dispatch("failed") { error("取消") } }
        navigator.navigateTo(Page.Detail)
        assertNull(transitions.page(1, stack.last()).source)
        transitions.dispatch("auth") { navigator.navigateTo(Page.Protected) }
        assertEquals(Page.Login, stack.last())
        assertNull(transitions.page(2, stack.last()).source)
        transitions.dispatch("replace") {
            navigator.navigateTo(Page.Detail, NavigationOptions(popUpToRoute = Page.Home))
        }
        assertEquals(2, stack.size)
        assertNull(transitions.page(1, stack.last()).source)
    }

    /** 原有特殊动画及恢复后的普通路由不需要重新绑定来源。 */
    @Test
    fun graphMetadataWinsAndRestoredPageFallsBack() {
        transitions.dispatch("row") { navigator.navigateTo(Page.Detail) }
        val metadata = AppPageTransition.Zoom.metadata("photo")
        val entry = NavEntry<NavKey>(Page.Detail, metadata = metadata) {}
        assertEquals(metadata, transitions.page(1, stack.last()).decorate(entry).metadata)
        val plain = NavEntry<NavKey>(Page.Detail) {}
        assertTrue(ContainerTransitions().page(1, stack.last()).decorate(plain).metadata.isEmpty())
    }

    /** 仅原页面的保存成功回调使用来源，栈发生变化后降级。 */
    @Test
    fun deferredActionKeepsSourceOnlyForOriginalStack() {
        lateinit var open: (NavKey) -> Unit
        transitions.dispatch("editor") {
            open = transitions.preserve { navigator.navigateTo(it) }
        }
        open(Page.Detail)
        assertEquals("editor", transitions.page(1, stack.last()).source)
        navigator.navigateBack()
        open(Page.Detail)
        assertNull(transitions.page(1, stack.last()).source)
    }

    /** 多个行点击同时等待时，仅首个成功入栈的回调保留来源。 */
    @Test
    fun pendingClickExpiresAfterNavigation() {
        val transitions = ContainerTransitions()
        val first = transitions.pendingDispatch("head") { transitions.push(1, singlePush = true) }
        val second = transitions.pendingDispatch("tail") { error("不应从旧页面重复跳转") }
        first()
        second()
        assertEquals("head", transitions.page(1, Page.Detail).source)
    }
}
