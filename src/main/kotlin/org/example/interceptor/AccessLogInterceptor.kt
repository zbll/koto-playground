package org.example.interceptor

import com.sun.net.httpserver.HttpExchange
import com.utils.LoggerFactory
import org.example.web.Response
import org.example.web.interceptor.Interceptor

/**
 * 访问耗时拦截器示例：beforeRequest 记录开始时间，afterRequest 输出处理耗时。
 * 用 HttpExchange.attribute 在前后两次调用间传递数据。
 */
class AccessLogInterceptor : Interceptor {

    override fun beforeRequest(exchange: HttpExchange): Response? {
        exchange.setAttribute("startNanos", System.nanoTime())
        return null // 放行
    }

    override fun afterRequest(exchange: HttpExchange, response: Response): Response {
        val start = exchange.getAttribute("startNanos") as Long
        val costMs = (System.nanoTime() - start) / 1_000_000
        LoggerFactory.getLogger(AccessLogInterceptor::class).info { "${exchange.requestURI}请求处理耗时 ${costMs}ms" }
        return response
    }
}
