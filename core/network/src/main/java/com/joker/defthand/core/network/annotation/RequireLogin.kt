package com.joker.defthand.core.network.annotation

/**
 * 需要登录
 *
 * 标注在 Retrofit Service 方法上，认证拦截器会校验登录状态，
 * 未登录时直接抛出登录异常，避免发送无效请求。
 *
 * @author Joker.X
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequireLogin
