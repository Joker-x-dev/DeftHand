package com.joker.defthand.core.network.annotation

import javax.inject.Qualifier

/**
 * 外部端点限定符。
 *
 * 标注由用户提供地址、且自带凭据（如用户自己的 LLM API Key）的第三方端点。
 *
 * 这类请求**不能**复用业务网络客户端：业务客户端的 `AuthInterceptor` 会无条件把本应用
 * 的登录 token 写入 `Authorization`，既会覆盖用户填写的 API Key 导致接口不可用，
 * 也属于把自家凭据发往第三方地址。因此外部端点使用单独一份共享客户端，
 * 共享连接池与日志能力，但只携带请求方自己声明的鉴权头。
 *
 * @author Joker.X
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ExternalApi
