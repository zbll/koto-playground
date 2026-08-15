package org.example.web.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.web.Response

/**
 * 统一请求拦截器，用于在请求分发前后插入横切逻辑。
 *
 * 职责：提供两个钩子——beforeRequest 在请求分发到 controller 之前执行，
 * afterRequest 在分发完成、响应写出之前执行。
 *
 * 使用场景：鉴权、限流、请求日志、响应头注入等横切关注点；
 * 通过 WebServer.addInterceptor 注册，多个拦截器按注册顺序执行。
 *
 * 注意：
 * - beforeRequest 返回非 null Response 时立即短路，不再执行后续拦截器与 controller；
 * - afterRequest 返回的 Response 会覆盖原响应，作为下一个拦截器的输入，链式传递；
 * - 拦截器方法抛出异常会被 RouterHandler 捕获并转成 500（interceptor error）。
 *
 * 使用示例：
 * ```
 * class AuthInterceptor : Interceptor {
 *     override fun beforeRequest(exchange: HttpExchange): Response? {
 *         val token = exchange.requestHeaders.getFirst("Authorization")
 *         return if (token == null) ApiResult.error(401, "unauthorized").toResponse() else null
 *     }
 * }
 * ```
 */
interface Interceptor {

    /**
     * 请求分发前调用。
     *
     * @param exchange 当前（缓存包装后的）HTTP 交换对象
     * @return 非 null 表示短路，直接作为响应返回并跳过后续拦截器与 controller；null 表示放行
     */
    fun beforeRequest(exchange: HttpExchange): Response? = null

    /**
     * 请求分发后调用。
     *
     * @param exchange 当前（缓存包装后的）HTTP 交换对象
     * @param response controller（或前序拦截器）产出的响应
     * @return 覆盖后的响应，作为下一个拦截器的输入并最终写出
     */
    fun afterRequest(exchange: HttpExchange, response: Response): Response = response
}
