package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import org.example.web.Response
import org.example.web.interceptor.Interceptor

/**
 * HTTP 适配器：把请求转给 Router 分发，写响应。
 * 请求日志等横切关注点由拦截器承担（如 RequestLogInterceptor）。
 */
class RouterHandler(
    private val router: Router,
    private val interceptors: List<Interceptor> = emptyList(),
) : HttpHandler {

    override fun handle(exchange: HttpExchange) {
        val method = exchange.requestMethod
        val path = exchange.requestURI.path
        // 先缓存请求体：controller 通过包装后的 exchange 仍能读到完整入参
        val requestBody = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        val cachedExchange = CachedHttpExchange(exchange, requestBody.toByteArray(Charsets.UTF_8))

        // 请求前拦截：任一拦截器返回非 null 即短路，不再执行后续拦截器和 controller
        for (interceptor in interceptors) {
            val shortCircuit = try {
                interceptor.beforeRequest(cachedExchange)
            } catch (e: Exception) {
                Response(500, """{"error":"interceptor error"}""")
            }
            if (shortCircuit != null) {
                // 短路响应同样经过 after 链，保证日志等拦截器完整处理
                respond(exchange, applyAfterChain(cachedExchange, shortCircuit))
                return
            }
        }

        val dispatched = router.dispatch(method, path, cachedExchange)
        respond(exchange, applyAfterChain(cachedExchange, dispatched))
    }

    /** 请求后拦截：链式传递，每个拦截器的返回值作为下一个的输入；出错即中断并返回 500 */
    private fun applyAfterChain(exchange: HttpExchange, initial: Response): Response {
        var response = initial
        for (interceptor in interceptors) {
            try {
                response = interceptor.afterRequest(exchange, response)
            } catch (e: Exception) {
                return Response(500, """{"error":"interceptor error"}""")
            }
        }
        return response
    }

    /** 写入响应头、响应体并关闭连接 */
    private fun respond(exchange: HttpExchange, response: Response) {
        val bytes = response.body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", response.contentType)
        exchange.sendResponseHeaders(response.status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
        exchange.close()
    }
}
