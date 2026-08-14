package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import org.example.web.Response
import org.example.web.annotation.DeleteMapping
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PatchMapping
import org.example.web.annotation.PostMapping
import org.example.web.annotation.PutMapping
import org.example.web.annotation.RequestMapping
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/** 一条已注册的路由：HTTP 方法 + 路径 → 目标对象上的方法 */
data class Route(
    val httpMethod: String,
    val path: String,
    val target: Any,
    val method: Method,
) {
    /** 调用目标方法；约定参数为 0 个或 1 个 HttpExchange */
    fun invoke(exchange: HttpExchange?): Response {
        val result = if (method.parameterCount == 0) {
            method.invoke(target)
        } else {
            // 必须用 spread 展开成单个参数传给 Java 反射 vararg；
            // 直接传数组会被 Kotlin 当作单个 Object 值，导致参数不匹配
            method.invoke(target, *arrayOf<Any?>(exchange))
        }
        return result as Response
    }
}

/**
 * 注解路由注册与分发。
 * 用 Java 反射扫描类级 @RequestMapping 前缀与方法上的路由注解构建路由表，零依赖。
 */
class Router {

    private val routes = mutableListOf<Route>()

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
            ?: return Response(404, """{"error":"not found"}""")
        return try {
            route.invoke(exchange)
        } catch (e: InvocationTargetException) {
            // 业务方法内部未捕获的异常
            Response(500, """{"error":"internal error"}""")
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

    /** 路由方法签名约定：返回 Response，参数为 0 个或 1 个 HttpExchange */
    private fun validateSignature(method: Method) {
        require(method.returnType == Response::class.java) {
            "路由方法 ${method.name} 必须返回 Response"
        }
        val ok = method.parameterCount == 0 ||
            (method.parameterCount == 1 && method.parameterTypes[0] == HttpExchange::class.java)
        require(ok) { "路由方法 ${method.name} 的参数只能是 0 个或 1 个 HttpExchange" }
    }
}
