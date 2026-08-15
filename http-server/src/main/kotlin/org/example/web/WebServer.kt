package org.example.web

import com.sun.net.httpserver.HttpServer
import org.example.logger.Logger
import org.example.logger.LoggerFactory
import org.example.web.binder.RequestBinder
import org.example.web.interceptor.Interceptor
import org.example.web.router.Router
import org.example.web.router.RouterHandler
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 轻量 HTTP 服务器封装：绑定端口、注册 controller、启动/停止。
 *
 * 职责：作为框架对外的核心入口，把 [Router]、拦截器列表与 [RequestBinder] 的大小上限配置组合在一起，
 * 基于 JDK 内置的 [HttpServer] 提供一个可独立运行的 HTTP 服务。
 *
 * 使用场景：在应用的 main 函数中创建实例，注册 controller 与拦截器后调用 [start] 启动；
 * 测试环境可传入端口 0 让系统分配空闲端口，再通过 [actualPort] 获取真实监听端口。
 *
 * 使用示例：
 * ```
 * val server = WebServer(8080)
 *     .register(MessageController())
 *     .addInterceptor(RequestLogInterceptor())
 *     .errorHandler(MyErrorHandler())
 * server.start()
 * // ... 应用运行 ...
 * server.stop()
 * ```
 *
 * 注意：
 * - [start] 只能调用一次，重复调用会抛出 [IllegalArgumentException]；
 * - [start] 默认会注册 JVM 关闭钩子，进程退出（Ctrl+C / kill）时自动停止服务并释放日志资源；
 *   需要自行编排关闭顺序时可传 `registerShutdownHook = false`；
 * - 实例本身非线程安全，注册与启动应在单线程内完成。
 *
 * @param port 监听端口，缺省从配置读取；传 0 表示由系统分配
 * @param config 服务器配置，控制线程数、日志截断长度、请求体大小上限等
 * @param logger 日志记录器，默认取模块统一的 "http-server" logger
 */
class WebServer(
    val port: Int = ServerConfig.load().port,
    private val config: ServerConfig = ServerConfig.load(),
    private val logger: Logger = LoggerFactory.getLogger("http-server"),
) {

    private val router = Router()
    private val interceptors = mutableListOf<Interceptor>()
    private var server: HttpServer? = null
    private var executor: ExecutorService? = null

    /**
     * 注册一个 controller 并返回自身，支持链式调用。
     *
     * 会反射扫描 controller 上带路由注解（GET/POST/PUT/DELETE/PATCH）的方法构建路由表；
     * 与已注册路由发生 HTTP 方法 + 路径冲突时立即抛出异常。
     *
     * @param controller 被注册的 controller 实例，无需继承任何基类
     * @return 返回自身，支持链式调用
     * @throws IllegalArgumentException 与已注册路由存在 "方法 + 路径" 冲突，或路由方法签名不合规时
     */
    fun register(controller: Any): WebServer {
        router.register(controller)
        return this
    }

    /**
     * 批量注册多个 controller 并返回自身，支持链式调用。
     *
     * 等价于对集合中的每个 controller 依次调用 [register]；与已注册路由冲突时抛异常。
     *
     * @param controllers 待注册的 controller 实例集合
     * @return 返回自身，支持链式调用
     */
    fun registerAll(controllers: Iterable<Any>): WebServer {
        controllers.forEach { register(it) }
        return this
    }

    /**
     * 注册一个拦截器（按注册顺序执行）并返回自身，支持链式调用。
     *
     * 拦截器在请求分发前（beforeRequest）与分发后（afterRequest）介入；
     * 多个拦截器按注册顺序依次执行。
     *
     * @param interceptor 拦截器实例，需实现 [Interceptor] 接口
     * @return 返回自身，支持链式调用
     */
    fun addInterceptor(interceptor: Interceptor): WebServer {
        interceptors += interceptor
        return this
    }

    /**
     * 注册自定义错误处理器，覆盖框架默认的 404/400/413/500 返回值。
     *
     * @param handler 错误处理器实现，需实现 [ErrorHandler] 接口
     * @return 返回自身，支持链式调用
     */
    fun errorHandler(handler: ErrorHandler): WebServer {
        router.errorHandler(handler)
        return this
    }

    /**
     * 绑定端口并启动服务，同时注册 JVM 关闭钩子；用固定大小线程池避免请求串行处理。
     *
     * 启动流程：应用 [RequestBinder.configure] 的请求体/文件大小上限配置 → 创建 [HttpServer] →
     * 设置线程池 → 注册根上下文路由处理器 → 启动监听 → 注册关闭钩子。
     *
     * @param registerShutdownHook 是否在本方法内注册 JVM 关闭钩子（停止服务 + 关闭日志）。
     *   默认 true；调用方需要统一编排多个资源（数据库/缓存/日志）的关闭顺序时传 false，
     *   自行注册一个钩子按序关闭，避免多个无序并发的关闭钩子。
     * @return 返回自身，支持链式调用
     * @throws IllegalArgumentException 服务已启动时重复调用
     */
    fun start(registerShutdownHook: Boolean = true): WebServer {
        require(server == null) { "服务器已启动，不能重复启动" }
        RequestBinder.configure(config.maxBodyBytes, config.maxFileSize)
        val httpServer = HttpServer.create(InetSocketAddress(port), 0)
        val executor = Executors.newFixedThreadPool(config.threads)
        httpServer.setExecutor(executor)
        httpServer.createContext("/", RouterHandler(router, interceptors.toList(), config.maxRequestBytes))
        httpServer.start()
        this.executor = executor
        server = httpServer
        logger.info { "服务已启动，地址 http://localhost:${actualPort()}" }

        // 进程结束（Ctrl+C / kill）时停止服务并释放日志资源；
        // 调用方若要统一编排多个资源的关闭顺序，可传 false 自行注册关闭钩子
        if (registerShutdownHook) {
            Runtime.getRuntime().addShutdownHook(Thread {
                stop()
                LoggerFactory.closeAll()
            })
        }
        return this
    }

    /**
     * 获取实际监听端口。
     *
     * 启动前返回构造时指定的端口；若端口传 0 由系统分配，则启动后这里返回系统分配的真实端口号。
     *
     * @return 实际监听端口号
     */
    fun actualPort(): Int = server?.address?.port ?: port

    /**
     * 停止服务，释放线程池与监听端口；重复调用无副作用。
     *
     * 服务未启动（或已停止）时调用是安全的空操作。
     *
     * @see start
     */
    fun stop() {
        server?.let {
            it.stop(0)
            executor?.shutdown()
            executor = null
            logger.info { "服务已停止" }
            server = null
        }
    }
}
