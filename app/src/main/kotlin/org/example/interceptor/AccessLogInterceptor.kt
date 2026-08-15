package org.example.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.logger.LoggerFactory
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
        // 前序拦截器短路时 beforeRequest 未执行，attribute 可能缺失；此处用安全转换，缺失则跳过耗时统计
        val start = exchange.getAttribute("startNanos") as? Long
        if (start != null) {
            val costMs = (System.nanoTime() - start) / 1_000_000
            LoggerFactory.getLogger(AccessLogInterceptor::class).info { "${exchange.requestURI}请求处理耗时 ${costMs}ms" }
        }
        return response
    }
}
