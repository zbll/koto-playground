package org.example.logger

/**
 * 日志级别枚举，按优先级从低到高排列。
 *
 * 职责：定义日志的五个级别档位，并暴露显式的 [priority] 数值供 [Logger] 做级别过滤比较。
 *
 * 使用场景：
 * - 作为 [Logger] 的 minLevel 或 [LoggerFactory] 全局配置的最小级别；
 * - 作为 [LogRecord.level] 记录单条日志的级别；
 * - 日志输出时展示在行首，如 `[INFO]`。
 *
 * 典型用法：
 * ```kotlin
 * val level = LogLevel.valueOf("debug".uppercase()) // DEBUG
 * if (LogLevel.ERROR.priority >= loggerMin.priority) { /* 可达 ERROR 级别 */ }
 * ```
 *
 * 注意事项：
 * - 使用显式 [priority] 字段而不是 ordinal，这样调整枚举声明顺序不会影响过滤逻辑；
 * - 优先级数值从 0 到 4 递增，数值越大级别越高；过滤规则为"级别 priority >= minLevel 才输出"。
 *
 * @property priority 该级别的优先级数值，数值越大级别越高；用于跨枚举的过滤比较。
 */
enum class LogLevel(val priority: Int) {
    /** 跟踪级别（最低），细粒度调试信息，通常只在本地开发时开启 */
    TRACE(0),

    /** 调试级别，用于记录方法调用、中间状态等调试信息 */
    DEBUG(1),

    /** 信息级别（默认），记录业务正常流转的关键节点 */
    INFO(2),

    /** 告警级别，提示可疑但不致命的情况 */
    WARN(3),

    /** 错误级别（最高之一），记录已发生的错误或异常 */
    ERROR(4),
}
