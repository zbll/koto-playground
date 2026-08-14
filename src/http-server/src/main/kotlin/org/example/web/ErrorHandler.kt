package org.example.web

import com.sun.net.httpserver.HttpExchange

/** 框架错误响应处理器；使用方可实现并注册以自定义错误返回值 */
interface ErrorHandler {

    /** 路由未命中 */
    fun notFound(exchange: HttpExchange?): Response = Response(404, """{"error":"not found"}""")

    /** 请求绑定失败（非法 JSON、字段类型错误等） */
    fun badRequest(exchange: HttpExchange?, message: String): Response =
        Response(400, """{"error":"$message"}""")

    /** 请求体或文件超过大小上限 */
    fun payloadTooLarge(exchange: HttpExchange?, message: String): Response =
        Response(413, """{"error":"$message"}""")

    /** 内部异常 */
    fun internalError(exchange: HttpExchange?): Response = Response(500, """{"error":"internal error"}""")
}

/** 框架默认错误处理器：使用方未注册时保持内置行为 */
object DefaultErrorHandler : ErrorHandler
