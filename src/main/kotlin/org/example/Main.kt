package org.example

import com.utils.ConsoleTarget
import com.utils.FileTarget
import com.utils.LogConfig
import com.utils.LogLevel
import com.utils.LoggerFactory
import org.example.controller.MessageController
import org.example.interceptor.AccessLogInterceptor
import org.example.repository.MessageRepository
import org.example.service.MessageService
import org.example.web.WebServer

fun main() {
    val config = AppConfig.load()
    configureLogger(config)

    // 组装三层：Controller -> Service -> Repository
    val repository = MessageRepository()
    val service = MessageService(repository, config.messageMaxLength)
    val controller = MessageController(service)
    val logger = LoggerFactory.getLogger(config.logName)

    // 注册 controller 后直接绑定端口启动；关闭钩子由 WebServer 内部处理
    WebServer(
        port = config.serverPort,
        logger = logger,
        maxLogBodyLength = config.logMaxBodyLength,
    ).addInterceptor(AccessLogInterceptor()).register(controller).start()
}

/** 按配置文件初始化全局日志：级别、输出目标和文件路径 */
private fun configureLogger(config: AppConfig) {
    val minLevel = LogLevel.valueOf(config.logLevelName.uppercase())
    LoggerFactory.configure(
        LogConfig(
            minLevel = minLevel,
            logName = config.logName,
            targets = listOf(
                ConsoleTarget(),
                FileTarget(config.logFile),
            ),
        ),
    )
}
