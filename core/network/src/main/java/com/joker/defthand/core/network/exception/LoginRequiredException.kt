package com.joker.defthand.core.network.exception

/**
 * 需要登录异常
 *
 * 当请求标注了 [com.joker.defthand.core.network.annotation.RequireLogin]
 * 且用户未登录时由认证拦截器抛出。
 *
 * @author Joker.X
 */
class LoginRequiredException : RuntimeException("登录已失效，请重新登录")
