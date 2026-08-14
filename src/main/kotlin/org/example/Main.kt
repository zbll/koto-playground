package org.example

import com.utils.LoggerFactory
import org.example.container.AppContext
import org.example.controller.MessageController
import org.example.database.DatabaseManager
import org.example.interceptor.AccessLogInterceptor
import org.example.repository.Messages
import org.example.redis.RedisClient
import org.example.web.WebServer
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
        transaction(database.exposedDatabase) { SchemaUtils.create(Messages) }
    } catch (e: Exception) {
        logger.error { "数据库连接失败：${e.message}" }
    }
    Runtime.getRuntime().addShutdownHook(Thread { database.close() })

    // Redis 模块自读 redis.properties 并初始化连接池；失败仅告警不阻塞启动
    val redis = RedisClient()
    try {
        logger.info { "Redis 连接成功：${redis.ping()}" }
    } catch (e: Exception) {
        logger.error { "Redis 连接失败：${e.message}" }
    }
    Runtime.getRuntime().addShutdownHook(Thread { redis.close() })

    // 容器自动装配三层：扫描 @Repository/@Service/@Controller，按构造器类型注入
    val context = AppContext()
        .provide(database)
        .provideValue(Int::class.java, config.messageMaxLength)
        .scan("org.example")
    val controller = context.get(MessageController::class.java)

    // http-server 自读 http-server.properties（端口），注册拦截器后启动
    WebServer()
        .addInterceptor(RequestLogInterceptor())
        .addInterceptor(AccessLogInterceptor())
        .register(controller)
        .start()
}
