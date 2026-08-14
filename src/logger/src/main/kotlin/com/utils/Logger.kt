package com.utils

import java.time.LocalDateTime

/**
 * 日志记录器。
 * constructor 为 internal：外部只能通过 LoggerFactory 获取实例。
 */
class Logger internal constructor(
    private val name: String,
    private val minLevel: LogLevel,
    private val targets: List<LogTarget>,
) {

    fun trace(message: () -> Any) = log(LogLevel.TRACE, message)
    fun debug(message: () -> Any) = log(LogLevel.DEBUG, message)
    fun info(message: () -> Any) = log(LogLevel.INFO, message)
    fun warn(message: () -> Any) = log(LogLevel.WARN, message)
    fun error(message: () -> Any) = log(LogLevel.ERROR, message)

    private fun log(level: LogLevel, message: () -> Any) {
        if (level.priority < minLevel.priority) return // 级别过滤
        // 惰性求值：message 是 lambda，只有级别通过后才真正拼接字符串
        val record = LogRecord(LocalDateTime.now(), level, name, message().toString())
        val formatted = LogFormatter.format(record)
        targets.forEach { it.write(record, formatted) } // 多个目标逐一输出
    }
}
