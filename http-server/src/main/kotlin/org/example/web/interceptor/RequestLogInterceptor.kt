package org.example.web.interceptor

import com.sun.net.httpserver.HttpExchange
import org.example.logger.Logger
import org.example.logger.LoggerFactory
import org.example.web.Response
import org.example.web.ServerConfig

/**
 * 请求日志拦截器：beforeRequest 收集请求信息（方法/路径/query/请求体）存入 attribute，
 * afterRequest 拼出完整请求日志并输出，格式与框架原硬编码日志一致。
 *
 * 职责：为每个请求输出一行结构化访问日志：方法、路径、状态码、query、请求体、响应体。
 *
 * 使用场景：需手动注册：WebServer.addInterceptor(RequestLogInterceptor(logger))；
 * 配合框架的 CachedHttpExchange 使用，读取请求体不会影响 controller 后续读取。
 *
 * 注意：
 * - beforeRequest 会完整读取请求体用于记录，依赖缓存包装才能让 controller 再次读到；
 * - 请求体/响应体会做换行转义与截断，保证日志始终是一行且长度可控。
 *
 * @param logger 日志记录器，默认取模块统一的 "http-server" logger
 * @param maxLogBodyLength 请求体/响应体的日志截断长度，默认从 [ServerConfig] 读取
 */
class RequestLogInterceptor(
    private val logger: Logger = LoggerFactory.getLogger("http-server"),
    private val maxLogBodyLength: Int = ServerConfig.load().maxLogBodyLength,
) : Interceptor {

    /**
     * 请求分发前收集请求快照存入 attribute "requestLog"。
     *
     * 读取请求方法、路径、query 与完整请求体，经 [summarize] 处理后暂存，
     * 供 [afterRequest] 组装日志。
     *
     * @param exchange 当前（缓存包装后的）HTTP 交换对象
     * @return 恒为 null，不短路请求
     */
    override fun beforeRequest(exchange: HttpExchange): Response? {
        val method = exchange.requestMethod
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery
        val requestBody = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        exchange.setAttribute("requestLog", RequestLog(method, path, summarize(query), summarize(requestBody)))
        return null
    }

    /**
     * 请求分发后读取快照并输出一行访问日志，原样返回响应。
     *
     * @param exchange 当前（缓存包装后的）HTTP 交换对象
     * @param response controller（或前序拦截器）产出的响应
     * @return 原样返回传入的 [response]，不做修改
     */
    override fun afterRequest(exchange: HttpExchange, response: Response): Response {
        // 前序拦截器短路时 beforeRequest 未执行，attribute 缺失；缺失则跳过日志，避免 NPE
        val log = exchange.getAttribute("requestLog") as? RequestLog ?: return response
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
        val masked = maskSensitive(value)
        val escaped = masked
            .replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return if (escaped.length > maxLogBodyLength) {
            "${escaped.take(maxLogBodyLength)}...（已截断）"
        } else {
            escaped
        }
    }

    /** 把敏感字段（accessToken/refreshToken）的值替换为 ***，防止 token 泄露到日志 */
    private fun maskSensitive(value: String): String {
        var result = value
        for (field in SENSITIVE_FIELDS) {
            result = result.replace(Regex("\"$field\":\"[^\"]*\""), "\"$field\":\"***\"")
        }
        return result
    }

    companion object {
        /** 日志中需要脱敏的敏感字段 */
        private val SENSITIVE_FIELDS = listOf("accessToken", "refreshToken")
    }
}
