package org.example.logger

import java.time.format.DateTimeFormatter

/**
 * 统一的日志格式化逻辑：把 [LogRecord] 转换为适合控制台/文件输出的单行文本。
 *
 * 职责：定义日志文本的排版规则，是日志系统输出环节唯一的格式化入口，
 * 保证所有输出目标（[ConsoleTarget]、[FileTarget] 等）看到的格式完全一致。
 *
 * 使用场景：
 * - [Logger] 内部把记录格式化后交给各 [LogTarget.write]；
 * - 实现自定义 [LogTarget] 时，可直接使用本对象生成整行文本。
 *
 * 典型用法：
 * ```kotlin
 * val record = LogRecord(LocalDateTime.now(), LogLevel.WARN, "my-app", "磁盘空间不足")
 * println(LogFormatter.format(record))
 * // 输出：2026-08-11 16:20:33.123 [WARN] my-app: 磁盘空间不足
 * ```
 *
 * 注意事项：
 * - 本对象无状态、线程安全，可在多线程下任意调用；
 * - 输出格式为单行（不含换行符），换行由输出目标负责（如 [FileTarget] 写入后调用 newLine）。
 */
object LogFormatter {

    /** 时间戳格式化器，精确到毫秒：`yyyy-MM-dd HH:mm:ss.SSS` */
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    /**
     * 将一条日志记录格式化为单行文本。
     *
     * 输出格式：`时间戳 [级别] 日志名称: 消息`，其中时间戳精确到毫秒，例如：
     * `2026-08-11 16:20:33.123 [INFO] loggerName: 消息`。
     *
     * @param record 待格式化的日志记录，不可为 null。
     * @return 格式化后的单行文本，末尾不含换行符。
     * @throws 不主动抛出异常；若传入的 [record] 为 null，会因 Kotlin 空安全检查抛出 [NullPointerException]。
     */
    fun format(record: LogRecord): String =
        "${record.timestamp.format(fmt)} [${record.level}] ${record.loggerName}: ${record.message}"
}
