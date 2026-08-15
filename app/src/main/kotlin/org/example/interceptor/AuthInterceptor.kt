package org.example.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.service.TokenService
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.interceptor.Interceptor

/**
 * 鉴权拦截器：保护指定路径前缀，校验 Bearer access token。
 * 校验通过后把 userId 写入 exchange attribute，供 controller 读取。
 */
class AuthInterceptor(
    private val tokenService: TokenService,
    private val protectedPrefixes: Set<String> = setOf("/api/me"),
) : Interceptor {

    override fun beforeRequest(exchange: HttpExchange): Response? {
        if (protectedPrefixes.none { exchange.requestURI.path.startsWith(it) }) return null
        val token = extractBearerToken(exchange)
            ?: return ApiResult.error(401, "未登录").toResponse()
        val userId = tokenService.verifyAccess(token)
            ?: return ApiResult.error(401, "access token 无效或已过期").toResponse()
        exchange.setAttribute("userId", userId)
        return null
    }
}

/** 从 Authorization 头提取 Bearer token；缺失或格式不符返回 null */
internal fun extractBearerToken(exchange: HttpExchange?): String? {
    val header = exchange?.requestHeaders?.getFirst("Authorization") ?: return null
    if (!header.startsWith("Bearer ", ignoreCase = true)) return null
    return header.substring(7).trim()
}
