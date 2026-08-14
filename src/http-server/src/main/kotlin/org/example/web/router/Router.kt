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

/** 一条已注册的路由：HTTP 方法 + 路径 → 目标对象上的方法 */
data class Route(
    val httpMethod: String,
    val path: String,
    val target: Any,
    val method: Method,
) {
    /**
     * 调用目标方法：按参数注解解析入参来源。
     * 参数可为 0 个、1 个 HttpExchange、@RequestBody DTO（从请求体绑定）、
     * @RequestParam 简单类型（从 query 绑定），或兼容模式下的无注解 DTO（从请求体绑定）。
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
 * 用 Java 反射扫描类级 @RequestMapping 前缀与方法上的路由注解构建路由表，零依赖。
 */
class Router(
    private var errorHandler: ErrorHandler = DefaultErrorHandler,
) {

    private val routes = mutableListOf<Route>()

    /** 注册自定义错误处理器（可重复设置，最后一次生效） */
    fun errorHandler(handler: ErrorHandler): Router {
        errorHandler = handler
        return this
    }

    /** 注册一个 controller 对象，读取类级前缀并把方法路由拼接为完整路径 */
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

    /** 分发请求：查表调用对应方法，未命中返回 404；exchange 生产环境传入真实对象，测试可为 null */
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

    /** 从方法上读取路由注解，返回 (HTTP 方法, 路径) 或 null */
    private fun findMapping(method: Method): Pair<String, String>? {
        method.getAnnotation(GetMapping::class.java)?.let { return "GET" to it.path }
        method.getAnnotation(PostMapping::class.java)?.let { return "POST" to it.path }
        method.getAnnotation(PutMapping::class.java)?.let { return "PUT" to it.path }
        method.getAnnotation(DeleteMapping::class.java)?.let { return "DELETE" to it.path }
        method.getAnnotation(PatchMapping::class.java)?.let { return "PATCH" to it.path }
        return null
    }

    /**
     * 路由方法签名约定：返回 Response。
     * 参数绑定方式：HttpExchange 至多 1 个；@RequestBody DTO 或无注解 DTO（兼容模式）至多 1 个；
     * @RequestParam 简单类型可多个。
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

    /** 简单类型：String / Int / Long / Boolean 及包装类，@RequestParam 可绑定 */
    private fun isSimpleType(type: Class<*>): Boolean =
        type == String::class.java ||
            type == Int::class.java || type == java.lang.Integer::class.java ||
            type == Long::class.java || type == java.lang.Long::class.java ||
            type == Boolean::class.java || type == java.lang.Boolean::class.java

    /** DTO 类：非原始类型且非 String，从请求体绑定 */
    private fun isDtoType(type: Class<*>): Boolean =
        !type.isPrimitive && type != String::class.java
}
