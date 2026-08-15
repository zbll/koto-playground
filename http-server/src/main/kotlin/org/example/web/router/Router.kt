package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import org.example.web.DefaultErrorHandler
import org.example.web.ErrorHandler
import org.example.web.Response
import org.example.web.annotation.DeleteMapping
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PatchMapping
import org.example.web.annotation.PostMapping
import org.example.web.annotation.PutMapping
import org.example.web.annotation.RequestBody
import org.example.web.annotation.RequestMapping
import org.example.web.annotation.RequestParam
import org.example.web.binder.RequestBinder
import org.example.web.binder.RequestBindingException
import org.example.web.binder.RequestBodyTooLargeException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Parameter

/**
 * 一条已注册的路由：HTTP 方法 + 路径 → 目标对象上的方法。
 *
 * @param httpMethod HTTP 方法（GET / POST / PUT / DELETE / PATCH 之一）
 * @param path 完整路由路径（类级前缀 + 方法路径，精确匹配，无路径参数）
 * @param target 承载该方法的 controller 实例
 * @param method 目标方法（[Method]），注册时已通过 trySetAccessible 标记可访问
 */
data class Route(
    val httpMethod: String,
    val path: String,
    val target: Any,
    val method: Method,
) {
    /**
     * 调用目标方法：按参数注解解析入参来源。
     *
     * 参数可为 0 个、1 个 HttpExchange、@RequestBody DTO（从请求体绑定）、
     * @RequestParam 简单类型（从 query 绑定），或兼容模式下的无注解 DTO（从请求体绑定）。
     *
     * @param exchange 当前 HTTP 交换对象；测试场景可为 null（此时方法不能依赖请求体/query 绑定参数）
     * @return 目标方法返回的 [Response]
     * @throws InvocationTargetException 目标方法内部抛出异常时（由 Router.dispatch 捕获转 500）
     * @throws RequestBindingException 参数绑定失败时（由 Router.dispatch 捕获转 400）
     */
    fun invoke(exchange: HttpExchange?): Response {
        val result = if (method.parameterCount == 0) {
            method.invoke(target)
        } else {
            val args = method.parameters.map { resolveArgument(exchange, it) }
            method.invoke(target, *args.toTypedArray())
        }
        return result as Response
    }

    /** 按注解解析单个参数；无注解参数沿用旧行为从请求体绑定 */
    private fun resolveArgument(exchange: HttpExchange?, param: Parameter): Any? {
        if (param.type == HttpExchange::class.java) return exchange
        val exchangeOrNull = exchange ?: throw IllegalStateException("参数绑定需要 HttpExchange")
        if (param.getAnnotation(RequestBody::class.java) != null) {
            return RequestBinder.bind(exchangeOrNull, param.type)
        }
        val query = param.getAnnotation(RequestParam::class.java)
        if (query != null) {
            return RequestBinder.bindQuery(exchangeOrNull, query.value, query.required, param.type)
        }
        return RequestBinder.bind(exchangeOrNull, param.type)
    }
}

/**
 * 注解路由注册与分发。
 *
 * 职责：用 Java 反射扫描类级 [RequestMapping] 前缀与方法上的路由注解构建路由表，
 * 并在请求到达时按 "HTTP 方法 + 路径" 精确匹配分发到 controller 方法，零依赖。
 *
 * 使用场景：由 WebServer 内部使用；也可在测试中直接构造，传入 null 的 exchange 调用 [dispatch]。
 *
 * 注意：
 * - 路由为精确匹配，不支持路径参数/通配符；
 * - 注册时校验方法签名与路由冲突，违规会抛 [IllegalArgumentException]；
 * - 分发时捕获绑定异常、超限异常与目标方法内部异常，转交 [ErrorHandler] 生成响应。
 *
 * @param errorHandler 错误处理器，缺省使用 [DefaultErrorHandler]
 */
class Router(
    private var errorHandler: ErrorHandler = DefaultErrorHandler,
) {

    private val routes = mutableListOf<Route>()

    /**
     * 注册自定义错误处理器（可重复设置，最后一次生效）。
     *
     * @param handler 错误处理器实现
     * @return 返回自身，支持链式调用
     */
    fun errorHandler(handler: ErrorHandler): Router {
        errorHandler = handler
        return this
    }

    /**
     * 注册一个 controller 对象，读取类级前缀并把方法路由拼接为完整路径。
     *
     * 扫描 controller 类上所有方法并读取路由注解构建路由表；完整路径 = 类级 [RequestMapping] 前缀 + 方法路径。
     *
     * @param controller 被注册的 controller 实例
     * @throws IllegalArgumentException 路由冲突或路由方法签名不合规时
     */
    fun register(controller: Any) {
        // 类级 @RequestMapping 提供路径前缀；无前缀时保持方法原始路径
        val prefix = controller.javaClass.getAnnotation(RequestMapping::class.java)?.path ?: ""
        for (method in controller.javaClass.methods) {
            val (httpMethod, path) = findMapping(method) ?: continue
            val fullPath = prefix + path
            require(routes.none { it.httpMethod == httpMethod && it.path == fullPath }) {
                "路由冲突：$httpMethod $fullPath"
            }
            validateSignature(method)
            method.trySetAccessible() // 允许反射调用非 public 类上的方法（如测试内定义的 controller）
            routes += Route(httpMethod, fullPath, controller, method)
        }
    }

    /**
     * 分发请求：查表调用对应方法，未命中返回 404；exchange 生产环境传入真实对象，测试可为 null。
     *
     * 异常映射：绑定失败→400（badRequest），请求体/文件超限→413（payloadTooLarge），
     * 目标方法内部异常→500（internalError）。
     *
     * @param httpMethod HTTP 方法（GET / POST / PUT / DELETE / PATCH）
     * @param path 请求路径（不含 query string）
     * @param exchange 当前 HTTP 交换对象；测试场景可为 null
     * @return 分发给 controller 或错误处理器生成的响应
     */
    fun dispatch(httpMethod: String, path: String, exchange: HttpExchange?): Response {
        val route = routes.find { it.httpMethod == httpMethod && it.path == path }
            ?: return errorHandler.notFound(exchange)
        return try {
            route.invoke(exchange)
        } catch (e: RequestBindingException) {
            errorHandler.badRequest(exchange, e.message ?: "bad request")
        } catch (e: RequestBodyTooLargeException) {
            errorHandler.payloadTooLarge(exchange, e.message ?: "request body too large")
        } catch (e: InvocationTargetException) {
            errorHandler.internalError(exchange)
        }
    }

    /** 从方法上读取路由注解，返回 (HTTP 方法, 路径)；无路由注解返回 null */
    private fun findMapping(method: Method): Pair<String, String>? {
        method.getAnnotation(GetMapping::class.java)?.let { return "GET" to it.path }
        method.getAnnotation(PostMapping::class.java)?.let { return "POST" to it.path }
        method.getAnnotation(PutMapping::class.java)?.let { return "PUT" to it.path }
        method.getAnnotation(DeleteMapping::class.java)?.let { return "DELETE" to it.path }
        method.getAnnotation(PatchMapping::class.java)?.let { return "PATCH" to it.path }
        return null
    }

    /**
     * 校验路由方法签名。
     *
     * 约定：返回 [Response]；HttpExchange 参数至多 1 个且无需来源注解；@RequestBody DTO 或无注解 DTO
     * （兼容模式）至多 1 个；@RequestParam 简单类型可多个；同一参数不能同时标注 @RequestBody 与 @RequestParam。
     *
     * @param method 待校验的路由方法
     * @throws IllegalArgumentException 签名不合规时
     */
    private fun validateSignature(method: Method) {
        require(method.returnType == Response::class.java) {
            "路由方法 ${method.name} 必须返回 Response"
        }
        var exchangeCount = 0
        var bodyCount = 0
        for (param in method.parameters) {
            val hasBody = param.getAnnotation(RequestBody::class.java) != null
            val hasQuery = param.getAnnotation(RequestParam::class.java) != null
            require(!(hasBody && hasQuery)) {
                "路由方法 ${method.name} 的参数不能同时标注 @RequestBody 和 @RequestParam"
            }
            when {
                param.type == HttpExchange::class.java -> {
                    require(!hasBody && !hasQuery) {
                        "路由方法 ${method.name} 的 HttpExchange 参数无需来源注解"
                    }
                    exchangeCount++
                    require(exchangeCount <= 1) { "路由方法 ${method.name} 最多 1 个 HttpExchange 参数" }
                }
                hasQuery -> require(isSimpleType(param.type)) {
                    "路由方法 ${method.name} 的 @RequestParam 参数必须是简单类型（String/Int/Long/Boolean）"
                }
                else -> {
                    // @RequestBody 或无注解 DTO 都从请求体绑定
                    require(isDtoType(param.type)) {
                        "路由方法 ${method.name} 的参数必须是 HttpExchange、@RequestBody DTO 或 @RequestParam 简单类型"
                    }
                    bodyCount++
                    require(bodyCount <= 1) { "路由方法 ${method.name} 最多 1 个请求体参数（@RequestBody 或 DTO）" }
                }
            }
        }
    }

    /** 简单类型判定：String / Int / Long / Boolean 及包装类，@RequestParam 可绑定 */
    private fun isSimpleType(type: Class<*>): Boolean =
        type == String::class.java ||
            type == Int::class.java || type == java.lang.Integer::class.java ||
            type == Long::class.java || type == java.lang.Long::class.java ||
            type == Boolean::class.java || type == java.lang.Boolean::class.java

    /** DTO 类判定：非原始类型且非 String，从请求体绑定 */
    private fun isDtoType(type: Class<*>): Boolean =
        !type.isPrimitive && type != String::class.java
}
