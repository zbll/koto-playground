package org.example.lifecycle

import org.example.AppConfig
import org.example.container.AppContext
import org.example.database.DatabaseManager
import org.example.interceptor.AccessLogInterceptor
import org.example.interceptor.AuthInterceptor
import org.example.logger.Logger
import org.example.redis.RedisClient
import org.example.security.JwtCodec
import org.example.service.TokenService
import org.example.web.WebServer
import org.example.web.ErrorHandler
import org.example.web.annotation.Controller
import org.example.web.interceptor.RequestLogInterceptor

/**
 * HTTP 服务生命周期：负责 HTTP 服务的完整组装与启停。
 *
 * 启动时创建鉴权服务、容器装配并启动 WebServer 监听端口；关闭时停止服务。
 * 依赖 [config] 配置与 [database]/[redis] 底层资源实例，由外部传入；
 * [errorHandler] 可选：传入后在启动时注册到 WebServer，用于覆盖框架默认错误响应
 * （如 @Auth 未认证时的 401），main 中可据此定制。
 */
class HttpLifecycle(
    private val config: AppConfig,
    private val database: DatabaseManager,
    private val redis: RedisClient,
    private val logger: Logger,
    private val errorHandler: ErrorHandler? = null,
) : Lifecycle {

    private lateinit var server: WebServer

    override fun start() {
        val tokenService = TokenService(
            redis,
            JwtCodec(config.jwtSecret),
            config.accessTokenTtlSeconds,
            config.refreshTokenTtlSeconds,
        )
        val context = AppContext()
            .provide(database)
            .provide(tokenService)
            .provideValue(Int::class.java, config.messageMaxLength)
            .scan("org.example")
        val webServer = WebServer()
        errorHandler?.let { webServer.errorHandler(it) }
        server = webServer
            .addInterceptor(RequestLogInterceptor())
            .addInterceptor(AccessLogInterceptor())
            .addInterceptor(AuthInterceptor(tokenService))
            .registerAll(context.beansOf(Controller::class.java))
            .start(registerShutdownHook = false)
    }

    override fun stop() {
        if (::server.isInitialized) server.stop()
    }
}
