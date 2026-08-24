package org.example.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.service.TokenService
import org.example.web.RequestContext
import org.example.web.Response
import org.example.web.annotation.AUTH_USER_ATTRIBUTE
import org.example.web.interceptor.Interceptor

/**
 * 认证拦截器：尝试解析 Bearer access token，校验通过后把 userId 写入请求上下文。
 *
 * 职责：对每个请求做「尽力认证」——token 有效则向 [RequestContext] 写入
 * [AUTH_USER_ATTRIBUTE]（值为 userId），无效或缺失则不写入、不短路。
 * 是否强制登录由 [org.example.web.annotation.Auth] 注解声明，由框架在路由分发时兜底
 * 校验并抛出 [org.example.web.UnauthorizedException]（默认 401）。
 *
 * 使用场景：配合 @Auth 注解使用；公开端点即使不标注 @Auth 也可通过读取
 * [AUTH_USER_ATTRIBUTE] 获得「可选身份」（登录用户可感知、游客可匿名访问）。
 */
class AuthInterceptor(
    private val tokenService: TokenService,
) : Interceptor {

    override fun beforeRequest(exchange: HttpExchange): Response? {
        val token = extractBearerToken(exchange) ?: return null
        val userId = tokenService.verifyAccess(token) ?: return null
        RequestContext.setAttribute(AUTH_USER_ATTRIBUTE, userId)
        return null
    }
}

/** 从 Authorization 头提取 Bearer token；缺失或格式不符返回 null */
internal fun extractBearerToken(exchange: HttpExchange?): String? {
    val header = exchange?.requestHeaders?.getFirst("Authorization") ?: return null
    if (!header.startsWith("Bearer ", ignoreCase = true)) return null
    return header.substring(7).trim()
}
