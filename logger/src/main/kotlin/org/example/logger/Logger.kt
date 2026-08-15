package org.example.logger

import java.time.LocalDateTime

/**
 * 日志记录器：日志 API 的核心门面，负责"级别过滤 -> 惰性求值 -> 组装 [LogRecord] -> 分发到多目标"的完整流水线。
 *
 * 职责：
 * - 提供 trace/debug/info/warn/error 五档级别方法，屏蔽底层 [LogLevel]、[LogTarget] 的实现细节；
 * - 按构造时的 `minLevel` 对日志做级别过滤，未达到级别的调用直接丢弃，不产生任何输出；
 * - 接收惰性消息 lambda `() -> Any`，只有级别过滤通过后才真正求值拼接字符串，避免无谓开销。
 *
 * 使用场景：业务代码中记录日志的统一入口，配合 [LoggerFactory.getLogger] 获取实例后直接调用级别方法。
 *
 * 典型用法：
 * ```kotlin
 * val logger: Logger = LoggerFactory.getLogger("order")
 * logger.info { "创建订单，id=$orderId" }              // 惰性求值，参数只在真正记录时才拼接
 * logger.error { "处理订单失败：${e.stackTraceToString()}" }
 * ```
 *
 * 注意事项：
 * - 构造方法为 internal，外部只能通过 [LoggerFactory.getLogger] 获取实例，无法直接 new；
 * - 本类无共享可变状态，天然线程安全，可在多线程间共享同一个实例；
 * - [message] 参数是惰性 lambda，调用时请用 `{}` 包裹而非直接传字符串，
 *   否则即使级别被过滤也会先执行字符串拼接，失去惰性求值的意义。
 *
 * @property name 日志名称，用于在输出中标识日志来源（通常为类全限定名或业务模块名）。
 * @property minLevel 最小日志级别，低于该优先级的日志调用将被直接丢弃。
 * @property targets 日志输出目标列表，写日志时会依次写入每一个目标。
 */
class Logger internal constructor(
    private val name: String,
    private val minLevel: LogLevel,
    private val targets: List<LogTarget>,
) {

    /**
     * 记录一条 TRACE 级别（最低优先级）日志，通常用于细粒度的调试跟踪。
     *
     * 仅当 TRACE 的优先级不小于当前 Logger 的 minLevel 时才会真正输出，否则调用立即返回、无副作用。
     *
     * @param message 惰性消息提供者（lambda）。只有级别过滤通过后才会被调用求值，
     *        因此未达到级别时不会执行其中的字符串拼接或方法调用。
     * @return 无返回值
     * @throws 不会主动抛出异常；但若 [message] 求值过程中抛出异常，会原样向上传播。
     */
    fun trace(message: () -> Any) = log(LogLevel.TRACE, message)

    /**
     * 记录一条 DEBUG 级别日志，通常用于记录进入/退出方法、中间状态等调试信息。
     *
     * 仅当 DEBUG 的优先级不小于当前 Logger 的 minLevel 时才会真正输出，否则调用立即返回、无副作用。
     *
     * @param message 惰性消息提供者（lambda）。只有级别过滤通过后才会被调用求值。
     * @return 无返回值
     * @throws 不会主动抛出异常；但若 [message] 求值过程中抛出异常，会原样向上传播。
     */
    fun debug(message: () -> Any) = log(LogLevel.DEBUG, message)

    /**
     * 记录一条 INFO 级别日志，用于描述业务正常流转的关键节点信息。
     *
     * 这是默认的最低日志级别（[LogConfig.minLevel] 默认即为 INFO），多数生产环境默认可见。
     *
     * @param message 惰性消息提供者（lambda）。只有级别过滤通过后才会被调用求值。
     * @return 无返回值
     * @throws 不会主动抛出异常；但若 [message] 求值过程中抛出异常，会原样向上传播。
     */
    fun info(message: () -> Any) = log(LogLevel.INFO, message)

    /**
     * 记录一条 WARN 级别日志，用于提示可疑但不致命的情况，如重试、降级、配置异常等。
     *
     * @param message 惰性消息提供者（lambda）。只有级别过滤通过后才会被调用求值。
     * @return 无返回值
     * @throws 不会主动抛出异常；但若 [message] 求值过程中抛出异常，会原样向上传播。
     */
    fun warn(message: () -> Any) = log(LogLevel.WARN, message)

    /**
     * 记录一条 ERROR 级别日志，用于描述已发生的错误或异常，是需要重点关注的高优先级日志。
     *
     * @param message 惰性消息提供者（lambda）。只有级别过滤通过后才会被调用求值，
     *        通常传入错误描述或异常堆栈的字符串形式。
     * @return 无返回值
     * @throws 不会主动抛出异常；但若 [message] 求值过程中抛出异常，会原样向上传播。
     */
    fun error(message: () -> Any) = log(LogLevel.ERROR, message)

    /**
     * 统一的日志处理流水线：级别过滤 -> 惰性求值 -> 生成 [LogRecord] -> 格式化 -> 分发到所有目标。
     */
    private fun log(level: LogLevel, message: () -> Any) {
        if (level.priority < minLevel.priority) return // 级别过滤
        // 惰性求值：message 是 lambda，只有级别通过后才真正拼接字符串
        val record = LogRecord(LocalDateTime.now(), level, name, message().toString())
        val formatted = LogFormatter.format(record)
        targets.forEach { it.write(record, formatted) } // 多个目标逐一输出
    }
}
