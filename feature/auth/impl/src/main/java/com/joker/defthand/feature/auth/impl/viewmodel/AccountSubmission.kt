package com.joker.defthand.feature.auth.impl.viewmodel

import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.auth.api.R as AuthRes
import com.joker.defthand.feature.auth.api.form.AccountDraft
import com.joker.defthand.feature.auth.api.form.AccountForm
import com.joker.defthand.feature.auth.api.model.Auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * 登录和注册共享请求锁，认证数据写入完成前禁止重复提交。
 * @param scope 页面作用域
 * @param request 根据提交快照创建请求
 * @param onSuccess 持久化认证数据并完成导航
 */
internal fun AccountForm.submitAuth(
    scope: CoroutineScope,
    request: (AccountDraft) -> Flow<NetworkResponse<Auth>>,
    onSuccess: suspend (Auth, AccountDraft) -> Unit,
) {
    val snapshot = beginSubmit() ?: return
    scope.launch {
        try {
            var auth: Auth? = null
            // ResultHandler 在传入的作用域中启动子协程，等待刷新令牌与重试结束。
            coroutineScope {
                ResultHandler.handleResultWithData(
                    scope = this,
                    flow = request(snapshot).asResult(),
                    onData = { auth = it },
                )
            }
            auth?.let { onSuccess(it, snapshot) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 本地认证数据写入失败时保留输入，避免泄露凭据。
            AppSnackbar.show(AuthRes.string.login_failed)
        } finally {
            finishRequest()
        }
    }
}
