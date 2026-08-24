package org.example.web

import com.sun.net.httpserver.HttpExchange

/**
 * 框架错误响应处理器；使用方可实现并注册以自定义错误返回值。
 *
 * 职责：定义框架在路由未命中、绑定失败、超限、内部异常等场景下的响应生成策略。
 *
 * 使用场景：通过 [WebServer.errorHandler] 注册自定义实现，覆盖默认的 404/400/413/500 返回值；
 * 未注册时框架使用 [DefaultErrorHandler]。
 *
 * 注意：
 * - 各方法均有默认实现，接口实现方只需覆盖关心的分支；
 * - [exchange] 参数在测试环境下可能为 null，实现需容忍空值；
 * - 注册的自定义实现不应抛出异常，否则会导致连接异常关闭。
 */
interface ErrorHandler {

    /**
     * 路由未命中时的响应。
     *
     * @param exchange 原始（或缓存包装后的）HTTP 交换对象；测试场景可能为 null
     * @return 默认返回 404 + `{"error":"not found"}`
     */
    fun notFound(exchange: HttpExchange?): Response = ApiResult.error(404, "not found").toResponse()

    /**
     * 请求绑定失败（非法 JSON、字段类型错误、缺少必填参数等）时的响应。
     *
     * @param exchange 原始（或缓存包装后的）HTTP 交换对象；测试场景可能为 null
     * @param message 绑定失败的具体原因，会拼入响应体
     * @return 默认返回 400 + `{"error":"<message>"}`
     */
    fun badRequest(exchange: HttpExchange?, message: String): Response =
        ApiResult.error(400, message).toResponse()

    /**
     * 请求体或文件超过大小上限时的响应。
     *
     * @param exchange 原始（或缓存包装后的）HTTP 交换对象；测试场景可能为 null
     * @param message 超限的具体说明，会拼入响应体
     * @return 默认返回 413 + `{"error":"<message>"}`
     */
    fun payloadTooLarge(exchange: HttpExchange?, message: String): Response =
        ApiResult.error(413, message).toResponse()

    /**
     * 内部异常时的响应。
     *
     * 路由方法通过反射调用，目标方法内部抛出的异常会被包装后转到这里。
     *
     * @param exchange 原始（或缓存包装后的）HTTP 交换对象；测试场景可能为 null
     * @return 默认返回 500 + `{"error":"internal error"}`
     */
    fun internalError(exchange: HttpExchange?): Response = ApiResult.error(500, "internal error").toResponse()

    /**
     * 访问标注 [org.example.web.annotation.Auth] 的端点但未认证时的响应。
     *
     * 框架在路由分发时发现请求无认证标记，或 controller/service 主动抛出
     * [UnauthorizedException] 时调用；main 中可通过 [org.example.web.WebServer.errorHandler]
     * 注册自定义实现覆盖本分支。
     *
     * @param exchange 原始（或缓存包装后的）HTTP 交换对象；测试场景可能为 null
     * @return 默认返回 401 + `{"error":"未登录"}`
     */
    fun unauthorized(exchange: HttpExchange?): Response = ApiResult.error(401, "未登录").toResponse()
}

/**
 * 框架默认错误处理器：使用方未注册时保持内置行为。
 *
 * 直接复用 [ErrorHandler] 的全部默认实现，返回框架预置的 404/400/413/500 响应。
 */
object DefaultErrorHandler : ErrorHandler
