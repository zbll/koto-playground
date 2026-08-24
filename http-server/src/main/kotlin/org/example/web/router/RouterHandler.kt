package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import org.example.web.ApiResult
import org.example.web.RequestContext
import org.example.web.Response
import org.example.web.interceptor.Interceptor

/**
 * HTTP 适配器：把请求转给 [Router] 分发，写响应。
 *
 * 职责：作为 JDK HttpServer 的 HttpHandler 入口，完成请求体缓存、拦截器链执行、
 * 路由分发与响应写出的整体编排。
 *
 * 使用场景：由 WebServer.start 注册到根上下文 "/"；请求日志等横切关注点由拦截器承担
 * （如 RequestLogInterceptor）。
 *
 * 注意：
 * - 先缓存请求体（带硬上限）再执行拦截器与 controller，保证多方都能读到完整 body；
 * - 拦截器异常统一转 500；请求体超限直接返回 413；
 * - 处理完请求后关闭 exchange。
 *
 * @param router 路由分发器
 * @param interceptors 拦截器链，按列表顺序执行
 * @param maxRequestBytes 整体请求读取硬上限（字节），超过直接拒绝；默认 [MAX_REQUEST_BYTES]
 */
class RouterHandler(
    private val router: Router,
    private val interceptors: List<Interceptor> = emptyList(),
    /** 整体请求读取硬上限（字节），超过直接拒绝 */
    private val maxRequestBytes: Int = MAX_REQUEST_BYTES,
) : HttpHandler {

    /**
     * 处理单个 HTTP 请求：缓存请求体 → 执行请求前拦截 → 路由分发 → 执行请求后拦截 → 写出响应。
     *
     * @param exchange JDK 传入的 HTTP 交换对象
     */
    override fun handle(exchange: HttpExchange) {
        // 入口清空上一请求可能残留的上下文；异常/短路路径由 finally 兜底清理
        RequestContext.clear()
        try {
            val method = exchange.requestMethod
            val path = exchange.requestURI.path
            // 先缓存请求体（带大小上限）；controller 通过包装后的 exchange 仍能读到完整入参
            val requestBody = readBodyLimited(exchange) ?: run {
                respond(exchange, ApiResult.error(413, "请求体过大").toResponse())
                return
            }
            val cachedExchange = CachedHttpExchange(exchange, requestBody)

            // 请求前拦截：任一拦截器返回非 null 即短路，不再执行后续拦截器和 controller
            for (interceptor in interceptors) {
                val shortCircuit = try {
                    interceptor.beforeRequest(cachedExchange)
                } catch (e: Exception) {
                    ApiResult.error(500, "interceptor error").toResponse()
                }
                if (shortCircuit != null) {
                    // 短路响应同样经过 after 链，保证日志等拦截器完整处理
                    respond(exchange, applyAfterChain(cachedExchange, shortCircuit))
                    return
                }
            }

            val dispatched = router.dispatch(method, path, cachedExchange)
            respond(exchange, applyAfterChain(cachedExchange, dispatched))
        } finally {
            // 请求结束（成功 / 失败 / 短路）时清空线程上下文，防止线程池复用残留
            RequestContext.clear()
        }
    }

    /**
     * 读取请求体并限制大小：Content-Length 超限或累计读取超限返回 null（防 DoS）。
     *
     * 先用 Content-Length 头快速判断，再通过 readNBytes(maxRequestBytes + 1) 实际读取，
     * 多读出的 1 个字节用于判断实际是否超限。
     *
     * @param exchange 当前 HTTP 交换对象
     * @return 请求体字节；超限时返回 null（调用方应返回 413）
     */
    private fun readBodyLimited(exchange: HttpExchange): ByteArray? {
        val contentLength = exchange.requestHeaders.getFirst("Content-Length")?.toLongOrNull()
        if (contentLength != null && contentLength > maxRequestBytes) return null
        val bytes = exchange.requestBody.readNBytes(maxRequestBytes + 1)
        if (bytes.size > maxRequestBytes) return null
        return bytes
    }

    /**
     * 请求后拦截链：链式传递，每个拦截器的返回值作为下一个的输入；出错即中断并返回 500。
     *
     * @param exchange 当前 HTTP 交换对象
     * @param initial controller（或短路响应）产出的初始响应
     * @return 经过整条拦截器链处理后的最终响应
     */
    private fun applyAfterChain(exchange: HttpExchange, initial: Response): Response {
        var response = initial
        for (interceptor in interceptors) {
            try {
                response = interceptor.afterRequest(exchange, response)
            } catch (e: Exception) {
                return ApiResult.error(500, "interceptor error").toResponse()
            }
        }
        return response
    }

    /**
     * 写入响应头、响应体并关闭连接。
     *
     * 会设置 Content-Type 与 X-Content-Type-Options: nosniff 响应头。
     *
     * @param exchange 当前 HTTP 交换对象
     * @param response 要写出的响应
     */
    private fun respond(exchange: HttpExchange, response: Response) {
        val bytes = response.body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", response.contentType)
        exchange.responseHeaders.set("X-Content-Type-Options", "nosniff")
        exchange.sendResponseHeaders(response.status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
        exchange.close()
    }

    companion object {
        /** 整体请求读取硬上限默认值（字节）：1G，可经构造参数覆盖 */
        const val MAX_REQUEST_BYTES = 1024 * 1024 * 1024
    }
}
