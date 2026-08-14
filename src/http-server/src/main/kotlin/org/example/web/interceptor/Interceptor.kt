package org.example.web.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.web.Response

/**
 * 统一请求拦截器。
 * beforeRequest：请求分发前调用，返回非 null Response 立即短路（鉴权/限流），null 放行。
 * afterRequest：请求分发后调用，返回的 Response 覆盖原响应，多个拦截器按注册顺序链式传递。
 */
interface Interceptor {

    fun beforeRequest(exchange: HttpExchange): Response? = null

    fun afterRequest(exchange: HttpExchange, response: Response): Response = response
}
