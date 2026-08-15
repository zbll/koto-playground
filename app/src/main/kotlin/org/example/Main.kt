package org.example

import org.example.logger.LoggerFactory
import org.example.container.AppContext
import org.example.database.DatabaseManager
import org.example.interceptor.AccessLogInterceptor
import org.example.interceptor.AuthInterceptor
import org.example.repository.Messages
import org.example.repository.Users
import org.example.redis.RedisClient
import org.example.security.JwtCodec
import org.example.service.TokenService
import org.example.web.WebServer
import org.example.web.annotation.Controller
import org.example.web.interceptor.RequestLogInterceptor
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

fun main() {
    val config = AppConfig.load()

    // 各模块自初始化：logger 从 logger.properties 读取配置
    LoggerFactory.configureDefault()
    val logger = LoggerFactory.getLogger()

    // 数据库模块自读 database.properties 并初始化连接池；失败仅告警不阻塞启动
    val database = DatabaseManager()
    try {
        database.connection().use { logger.info { "数据库连接成功" } }
        transaction(database.exposedDatabase) { SchemaUtils.create(Messages, Users) }
    } catch (e: Exception) {
        logger.error { "数据库连接失败：${e.message}" }
    }

    // Redis 模块自读 redis.properties 并初始化连接池；失败仅告警不阻塞启动
    val redis = RedisClient()
    try {
        logger.info { "Redis 连接成功：${redis.ping()}" }
    } catch (e: Exception) {
        logger.error { "Redis 连接失败：${e.message}" }
    }

    // 鉴权组件：JWT 编解码器 + 双 token 服务（access JWT + refresh Redis，含 access 黑名单）
    val tokenService = TokenService(
        redis,
        JwtCodec(config.jwtSecret),
        config.accessTokenTtlSeconds,
        config.refreshTokenTtlSeconds,
    )

    // 容器自动装配：扫描 @Repository/@Service/@Controller，按构造器类型注入
    val context = AppContext()
        .provide(database)
        .provide(tokenService)
        .provideValue(Int::class.java, config.messageMaxLength)
        .scan("org.example")
    // http-server 自读 http-server.properties（端口），自动探测并注册所有 @Controller 后启动
    val server = WebServer()
        .addInterceptor(RequestLogInterceptor())
        .addInterceptor(AccessLogInterceptor())
        .addInterceptor(AuthInterceptor(tokenService))
        .registerAll(context.beansOf(Controller::class.java))
        .start(registerShutdownHook = false)

    // 统一注册一个关闭钩子，按序关闭资源：先停 HTTP 服务，再关数据库/Redis，最后关闭日志
    Runtime.getRuntime().addShutdownHook(Thread {
        server.stop()
        database.close()
        redis.close()
        LoggerFactory.closeAll()
    })
}
