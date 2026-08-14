package com.utils

/**
 * 日志级别，按优先级从低到高排列。
 * 使用显式 priority 字段而不是 ordinal，
 * 这样调整枚举声明顺序不会影响过滤逻辑。
 */
enum class LogLevel(val priority: Int) {
    TRACE(0),
    DEBUG(1),
    INFO(2),
    WARN(3),
    ERROR(4),
}
