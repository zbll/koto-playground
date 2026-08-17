package org.example

import org.example.database.DatabaseManager
import org.example.lifecycle.DatabaseLifecycle
import org.example.lifecycle.HttpLifecycle
import org.example.lifecycle.Lifecycle
import org.example.lifecycle.LoggingLifecycle
import org.example.lifecycle.RedisLifecycle
import org.example.redis.RedisClient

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

    // 生命周期组件：统一管理启动与关闭（启动按注册序，关闭按逆序）
    val lifecycles = listOf<Lifecycle>(
        logging,
        DatabaseLifecycle(database, logging.logger),
        RedisLifecycle(redis, logging.logger),
        HttpLifecycle(config, database, redis, logging.logger),
    )
    lifecycles.drop(1).forEach { it.start() }

    logging.runtimeLogger.info { "应用启动" }

    // 关闭钩子：逆序停止（HTTP → Redis → 数据库 → 日志）
    Runtime.getRuntime().addShutdownHook(Thread {
        logging.runtimeLogger.info { "应用关闭" }
        lifecycles.asReversed().forEach { it.stop() }
    })
}
