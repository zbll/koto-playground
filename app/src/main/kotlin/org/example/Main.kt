package org.example

import com.sun.net.httpserver.HttpExchange
import org.example.database.DatabaseManager
import org.example.lifecycle.DatabaseLifecycle
import org.example.lifecycle.HttpLifecycle
import org.example.lifecycle.Lifecycle
import org.example.lifecycle.LoggingLifecycle
import org.example.lifecycle.RedisLifecycle
import org.example.redis.RedisClient
import org.example.web.ApiResult
import org.example.web.ErrorHandler
import org.example.web.Response

fun main() {
    val config = AppConfig.load()

    // 日志系统最先启动：其他生命周期组件与运行日志都依赖它
    val logging = LoggingLifecycle()
    logging.start()

    // 未捕获异常处理器：记录到独立运行日志
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        logging.runtimeLogger.error { "未捕获异常（线程 ${thread.name}）：${throwable.stackTraceToString()}" }
    }

    // 底层资源实例（构造不启动连接）
    val database = DatabaseManager()
    val redis = RedisClient()

    // 覆盖 @Auth 未认证时的默认异常响应（ErrorHandler 其余分支保持框架默认）
    // 此处为覆盖点示例：不传 errorHandler 时使用框架默认 401「未登录」
    val errorHandler = object : ErrorHandler {
        override fun unauthorized(exchange: HttpExchange?): Response =
            ApiResult.error(401, "请先登录后再访问").toResponse()
    }

    // 生命周期组件：统一管理启动与关闭（启动按注册序，关闭按逆序）
    val lifecycles = listOf<Lifecycle>(
        logging,
        DatabaseLifecycle(database, logging.logger),
        RedisLifecycle(redis, logging.logger),
        HttpLifecycle(config, database, redis, logging.logger, errorHandler = errorHandler),
    )
    lifecycles.drop(1).forEach { it.start() }

    logging.runtimeLogger.info { "应用启动" }

    // 关闭钩子：逆序停止（HTTP → Redis → 数据库 → 日志）
    Runtime.getRuntime().addShutdownHook(Thread {
        logging.runtimeLogger.info { "应用关闭" }
        lifecycles.asReversed().forEach { it.stop() }
    })
}
