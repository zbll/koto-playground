package org.example.web.interceptor

import com.sun.net.httpserver.HttpExchange
import com.utils.Logger
import com.utils.LoggerFactory
import org.example.web.Response
import org.example.web.ServerConfig

/**
 * 请求日志拦截器：beforeRequest 收集请求信息（方法/路径/query/请求体）存入 attribute，
 * afterRequest 拼出完整请求日志并输出，格式与框架原硬编码日志一致。
 * 需手动注册：WebServer.addInterceptor(RequestLogInterceptor(logger))。
 */
class RequestLogInterceptor(
    private val logger: Logger = LoggerFactory.getLogger("http-server"),
    private val maxLogBodyLength: Int = ServerConfig.load().maxLogBodyLength,
) : Interceptor {

    override fun beforeRequest(exchange: HttpExchange): Response? {
        val method = exchange.requestMethod
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery
        val requestBody = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        exchange.setAttribute("requestLog", RequestLog(method, path, summarize(query), summarize(requestBody)))
        return null
    }

    override fun afterRequest(exchange: HttpExchange, response: Response): Response {
        val log = exchange.getAttribute("requestLog") as RequestLog
        logger.info {
            "${log.method} ${log.path} -> ${response.status}" +
                " | query=${log.query}" +
                " | requestBody=${log.requestBody}" +
                " | responseBody=${summarize(response.body)}"
        }
        return response
    }

    /** 请求快照：attribute 中传递的请求信息 */
    private data class RequestLog(
        val method: String,
        val path: String,
        val query: String,
        val requestBody: String,
    )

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
