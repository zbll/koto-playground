package org.example.web

import com.sun.net.httpserver.HttpServer
import com.utils.Logger
import com.utils.LoggerFactory
import org.example.web.binder.RequestBinder
import org.example.web.interceptor.Interceptor
import org.example.web.router.Router
import org.example.web.router.RouterHandler
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 轻量 HTTP 服务器封装：绑定端口、注册 controller、启动/停止。
 * 使用示例：
 *   WebServer(8080).register(controller).start()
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

    /** 注册一个 controller 并返回自身，支持链式调用 */
    fun register(controller: Any): WebServer {
        router.register(controller)
        return this
    }

    /** 注册一个拦截器（按注册顺序执行）并返回自身，支持链式调用 */
    fun addInterceptor(interceptor: Interceptor): WebServer {
        interceptors += interceptor
        return this
    }

    /** 注册自定义错误处理器，覆盖框架默认的 404/400/500 返回值 */
    fun errorHandler(handler: ErrorHandler): WebServer {
        router.errorHandler(handler)
        return this
    }

    /** 绑定端口并启动服务，同时注册 JVM 关闭钩子；用有界线程池避免单线程串行 */
    fun start(): WebServer {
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

        // 进程结束（Ctrl+C / kill）时停止服务并释放日志资源
        Runtime.getRuntime().addShutdownHook(Thread {
            stop()
            LoggerFactory.closeAll()
        })
        return this
    }

    /** 实际监听端口；传入 0 时由系统分配，用于测试 */
    fun actualPort(): Int = server?.address?.port ?: port

    /** 停止服务；重复调用无副作用 */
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
