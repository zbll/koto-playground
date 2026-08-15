package org.example.logger

import java.time.LocalDateTime

/**
 * 一条日志记录的不可变数据模型，是日志系统中各环节（过滤、格式化、输出）流转的统一载体。
 *
 * 职责：把"何时、什么级别、来自谁、什么内容"封装为一条自包含的日志记录，
 * 供 [LogFormatter.format] 格式化为文本，并交由 [LogTarget.write] 输出。
 *
 * 使用场景：
 * - [Logger] 在级别过滤通过后构造本对象；
 * - [LogTarget] 实现类通过 [LogTarget.write] 接收本对象，可用它实现富文本/结构化输出。
 *
 * 典型用法：
 * ```kotlin
 * val record = LogRecord(LocalDateTime.now(), LogLevel.INFO, "order", "创建订单")
 * println(LogFormatter.format(record)) // 2026-08-11 16:20:33.123 [INFO] order: 创建订单
 * ```
 *
 * 注意事项：
 * - 本类为 data class，自动生成 equals/hashCode/toString，且所有属性不可变，可安全共享；
 * - 消息内容在 [Logger] 中已由惰性 lambda 求值转为字符串，本类不再持有原始 lambda。
 *
 * @property timestamp 日志产生的时间戳，取自 [LocalDateTime.now]，用于格式化输出中的时间字段。
 * @property level 日志级别，决定该条日志的严重程度。
 * @property loggerName 产生该日志的日志名称，用于标识来源（通常为类全限定名或模块名）。
 * @property message 已求值的日志消息文本，是最终写入输出目标的正文内容。
 */
data class LogRecord(
    val timestamp: LocalDateTime,
    val level: LogLevel,
    val loggerName: String,
    val message: String,
)
