package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import com.utils.Logger
import org.example.web.Response
import org.example.web.interceptor.Interceptor

/**
 * HTTP 适配器：把请求转给 Router 分发，写响应并记录请求日志。
 */
class RouterHandler(
    private val router: Router,
    private val logger: Logger,
    private val interceptors: List<Interceptor> = emptyList(),
    private val maxLogBodyLength: Int = DEFAULT_MAX_LOG_BODY_LENGTH,
) : HttpHandler {

    companion object {
        /** 日志中入参/返回值默认最多记录的长度，防止超长内容刷屏 */
        const val DEFAULT_MAX_LOG_BODY_LENGTH = 500
    }

    override fun handle(exchange: HttpExchange) {
        val method = exchange.requestMethod
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery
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
                respond(exchange, shortCircuit)
                logRequest(method, path, query, requestBody, shortCircuit)
                return
            }
        }

        // 请求后拦截：链式传递，每个拦截器的返回值作为下一个的输入；出错即中断
        var response = router.dispatch(method, path, cachedExchange)
        for (interceptor in interceptors) {
            try {
                response = interceptor.afterRequest(cachedExchange, response)
            } catch (e: Exception) {
                response = Response(500, """{"error":"interceptor error"}""")
                break
            }
        }
        respond(exchange, response)
        logRequest(method, path, query, requestBody, response)
    }

    /** 写入响应头、响应体并关闭连接 */
    private fun respond(exchange: HttpExchange, response: Response) {
        val bytes = response.body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", response.contentType)
        exchange.sendResponseHeaders(response.status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
        exchange.close()
    }

    /** 记录请求行、入参（query + body）和返回值（状态码 + 响应体） */
    private fun logRequest(
        method: String,
        path: String,
        query: String?,
        requestBody: String,
        response: Response,
    ) {
        logger.info {
            "$method $path -> ${response.status}" +
                " | query=${summarize(query)}" +
                " | requestBody=${summarize(requestBody)}" +
                " | responseBody=${summarize(response.body)}"
        }
    }

    /** 转义换行并截断，保证日志始终是一行且长度可控；null 显示为 - */
    private fun summarize(value: String?): String {
        if (value == null) return "-"
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return if (escaped.length > maxLogBodyLength) {
            "${escaped.take(maxLogBodyLength)}...（已截断）"
        } else {
            escaped
        }
    }
}
