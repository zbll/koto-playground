package com.utils

import java.time.format.DateTimeFormatter

/** 统一的日志格式化逻辑 */
object LogFormatter {

    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    /** 输出格式：2026-08-11 16:20:33.123 [INFO] loggerName: 消息 */
    fun format(record: LogRecord): String =
        "${record.timestamp.format(fmt)} [${record.level}] ${record.loggerName}: ${record.message}"
}
