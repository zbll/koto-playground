package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import org.example.web.Response
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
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
 * 用 Java 反射扫描方法上的 @GetMapping/@PostMapping 构建路由表，零依赖。
 */
class Router {

    private val routes = mutableListOf<Route>()

    /** 注册一个 controller 对象，扫描其方法上的路由注解并校验签名 */
    fun register(controller: Any) {
        for (method in controller.javaClass.methods) {
            val (httpMethod, path) = findMapping(method) ?: continue
            require(routes.none { it.httpMethod == httpMethod && it.path == path }) {
                "路由冲突：$httpMethod $path"
            }
            validateSignature(method)
            method.trySetAccessible() // 允许反射调用非 public 类上的方法（如测试内定义的 controller）
            routes += Route(httpMethod, path, controller, method)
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
