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
import org.example.web.annotation.Controller
import org.example.web.interceptor.RequestLogInterceptor

/**
 * HTTP 服务生命周期：负责 HTTP 服务的完整组装与启停。
 *
 * 启动时创建鉴权服务、容器装配并启动 WebServer 监听端口；关闭时停止服务。
 * 依赖 [config] 配置与 [database]/[redis] 底层资源实例，由外部传入。
 */
class HttpLifecycle(
    private val config: AppConfig,
    private val database: DatabaseManager,
    private val redis: RedisClient,
    private val logger: Logger,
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
        server = WebServer()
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
