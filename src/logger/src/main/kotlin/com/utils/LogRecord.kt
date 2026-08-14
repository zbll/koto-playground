package com.utils

import java.time.LocalDateTime

/**
 * 一条日志记录的不可变数据。
 * data class 自动生成 equals/hashCode/toString。
 */
data class LogRecord(
    val timestamp: LocalDateTime,
    val level: LogLevel,
    val loggerName: String,
    val message: String,
)
