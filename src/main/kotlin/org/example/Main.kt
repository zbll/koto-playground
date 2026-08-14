package org.example

import com.utils.LoggerFactory
import org.example.controller.MessageController
import org.example.database.DatabaseManager
import org.example.interceptor.AccessLogInterceptor
import org.example.repository.MessageRepository
import org.example.repository.Messages
import org.example.service.MessageService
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

    // 组装三层：Controller -> Service -> Repository（Repository 持久化到数据库）
    val repository = MessageRepository(database)
    val service = MessageService(repository, config.messageMaxLength)
    val controller = MessageController(service)

    // http-server 自读 http-server.properties（端口），注册拦截器后启动
    WebServer()
        .addInterceptor(RequestLogInterceptor())
        .addInterceptor(AccessLogInterceptor())
        .register(controller)
        .start()
}
