package org.example.logger

import java.time.LocalDateTime
import java.util.Properties
import kotlin.reflect.KClass

/**
 * 全局日志配置：定义日志的默认名称、最小级别以及输出目标集合。
 *
 * 职责：
 * - 集中描述日志系统的全局行为，供 [LoggerFactory] 作为生成 [Logger] 时的默认来源；
 * - 提供开箱即用的默认值：默认 INFO 级别，同时输出到控制台与 `logs/logger.log` 文件。
 *
 * 使用场景：
 * - 不调用任何配置方法时，[LoggerFactory] 使用 [LogConfig] 的默认实例（即本类的默认参数）；
 * - 需要自定义时，构建一个本类实例并通过 [LoggerFactory.configure] 或 [LoggerFactory.configureDefault] 生效。
 *
 * 典型用法：
 * ```kotlin
 * val config = LogConfig(
 *     minLevel = LogLevel.DEBUG,
 *     logName = "my-app",
 *     targets = listOf(ConsoleTarget()),
 * )
 * LoggerFactory.configure(config)
 * ```
 *
 * 注意事项：
 * - 本类是不可变值对象（data class），可安全共享；
 * - 配置一旦经 [LoggerFactory.configure] 应用后即被工厂保存，此后对该实例的修改不影响已生成的 [Logger]。
 *
 * @property minLevel 全局最小日志级别，默认 [LogLevel.INFO]；低于该级别的日志调用会被丢弃。
 * @property logName 全局默认日志名称，默认 `"org.example.logger"`；调用无参的 [LoggerFactory.getLogger] 时使用。
 * @property targets 默认输出目标列表，默认同时使用 [ConsoleTarget]（控制台）与 [FileTarget]（按天滚动文件）。
 */
data class LogConfig(
    val minLevel: LogLevel = LogLevel.INFO,
    val logName: String = "org.example.logger",
    val targets: List<LogTarget> = listOf(
        ConsoleTarget(),
        FileTarget(DEFAULT_LOG_FILE),
    ),
) {
    companion object {
        /** 默认日志文件路径（相对应用工作目录），形如 `logs/logger.log` */
        const val DEFAULT_LOG_FILE = "logs/logger.log"
    }
}

/**
 * 获取 [Logger] 的唯一入口（工厂单例），负责全局日志配置的加载与 [Logger] 实例的创建。
 *
 * 职责：
 * - 持有并维护一份全局 [LogConfig]（含输出目标集合），是日志系统的全局状态中心；
 * - 通过 [getLogger] 系列方法按需创建 [Logger]，所有 [Logger] 共享同一份输出目标，目标为工厂级共享；
 * - 提供 [closeAll] 一次性释放所有目标占用的资源（如文件句柄），供应用退出时调用。
 *
 * 使用场景：应用启动时（可选）配置日志，业务代码中通过 [getLogger] 获取记录器。
 *
 * 典型用法：
 * ```kotlin
 * // 1. 可选：自定义配置或从 classpath 的 logger.properties 加载
 * LoggerFactory.configureDefault()
 * // 2. 获取记录器
 * val logger = LoggerFactory.getLogger("order")
 * logger.info { "服务启动" }
 * // 3. 应用退出前关闭，释放文件句柄
 * LoggerFactory.closeAll()
 * ```
 *
 * 注意事项：
 * - 全局配置在进程生命周期内可变，[configure]/[configureDefault] 会替换全局配置，
 *   但已创建出的 [Logger] 仍引用创建时刻的输出目标列表（目标列表为工厂级共享、覆盖式替换）；
 * - 本对象维护全局可变状态，配置方法适合在应用启动阶段单线程调用；
 * - 应用结束前应调用 [closeAll] 释放资源，否则文件型目标的缓冲内容可能丢失；
 * - [closeAll] 只应调用一次，重复调用需目标实现幂等（如 [FileTarget] 已做空指针保护）。
 */
object LoggerFactory {

    /** 全局日志配置，默认使用内置默认值；可通过 [configure]/[configureDefault] 替换 */
    private var config: LogConfig = LogConfig()

    /** 工厂级共享的输出目标列表，所有 [Logger] 共用同一份；随 [config] 一起更新 */
    private var targets: List<LogTarget> = config.targets

    /**
     * 重新配置全局日志设置。
     *
     * 该方法会整体替换当前配置与输出目标列表；调用后新获取的 [Logger] 将使用新配置，
     * 已获取的 [Logger] 继续沿用其创建时的目标列表。
     *
     * 副作用：本方法不负责关闭旧目标占用的资源；若旧目标持有文件句柄等资源，
     * 应在替换配置前先调用 [closeAll] 释放，避免句柄泄漏。
     *
     * @param config 新的全局日志配置，不可为 null。
     * @return 无返回值
     * @throws 不抛出异常。
     */
    fun configure(config: LogConfig) {
        this.config = config
        this.targets = config.targets
    }

    /**
     * 从 classpath 根路径的 `logger.properties` 读取配置并初始化全局日志设置。
     *
     * 支持的可读属性及默认值：
     * - `log.level`：日志级别（不区分大小写，需为 [LogLevel] 枚举名），缺省 `INFO`；
     * - `log.name`：默认日志名称，缺省 `org.example.logger`；
     * - `log.file`：日志文件路径，缺省 [LogConfig.DEFAULT_LOG_FILE]。
     *
     * 读取失败或属性缺失时自动回退到内置默认值；默认输出目标同时包含控制台与文件。
     *
     * @return 无返回值
     * @throws IllegalArgumentException 若 `log.level` 属性值不是合法的 [LogLevel] 枚举名。
     */
    fun configureDefault() {
        val props = Properties().apply {
            LoggerFactory::class.java.getResourceAsStream("/logger.properties")?.use { load(it) }
        }
        configure(
            LogConfig(
                minLevel = LogLevel.valueOf(props.getProperty("log.level", "INFO").uppercase()),
                logName = props.getProperty("log.name", "org.example.logger"),
                targets = listOf(
                    ConsoleTarget(),
                    FileTarget(props.getProperty("log.file", LogConfig.DEFAULT_LOG_FILE)),
                ),
            ),
        )
    }

    /**
     * 获取一个 [Logger] 实例，使用指定的名称与最小级别，输出目标为工厂级共享列表。
     *
     * 所有 [Logger] 共享工厂当前的输出目标，因此写日志会同时输出到所有已配置的目标。
     *
     * @param name 日志名称，默认取全局配置 [LogConfig.logName]。
     * @param minLevel 该记录器的最小日志级别，默认取全局配置 [LogConfig.minLevel]。
     * @return 新创建的 [Logger] 实例；多次调用返回彼此独立的实例（内部无共享可变状态）。
     * @throws 不抛出异常。
     */
    fun getLogger(
        name: String = config.logName,
        minLevel: LogLevel = config.minLevel,
    ): Logger = Logger(name, minLevel, targets)

    /**
     * 获取一个 [Logger] 实例，日志名称使用传入类的全限定名（便于从输出中定位日志来源）。
     *
     * 等价于 [getLogger]`(clazz.java.name, minLevel)`。
     *
     * @param clazz 目标类，其全限定名将作为日志名称。
     * @param minLevel 该记录器的最小日志级别，默认取全局配置 [LogConfig.minLevel]。
     * @return 新创建的 [Logger] 实例。
     * @throws 不抛出异常。
     */
    fun getLogger(clazz: KClass<*>, minLevel: LogLevel = config.minLevel): Logger =
        getLogger(clazz.java.name, minLevel)

    /**
     * 获取一个使用独立输出目标的 [Logger] 实例。
     *
     * 与全局 [getLogger] 的区别：返回的 Logger 使用传入的 [targets]，
     * 不随工厂全局目标变化，也不被 [closeAll] 自动关闭（需使用方自行调用 [LogTarget.close] 释放资源）。
     *
     * @param name 日志名称
     * @param targets 该 Logger 专属的输出目标列表
     * @param minLevel 该记录器的最小日志级别，默认取全局配置 [LogConfig.minLevel]
     * @return 新创建的 [Logger] 实例
     */
    fun getLogger(name: String, targets: List<LogTarget>, minLevel: LogLevel = config.minLevel): Logger =
        Logger(name, minLevel, targets)

    /**
     * 关闭日志系统：先向所有目标写入一条明确的关闭日志，再释放资源（如文件句柄）。
     *
     * 关闭日志不经过级别过滤，保证总会落盘；写入完成后依次调用每个目标的 [LogTarget.close]。
     *
     * @return 无返回值
     * @throws 若某个目标在写入或关闭过程中抛出的异常会向上传播；通常应在应用退出流程的最后调用。
     */
    fun closeAll() {
        val record = LogRecord(LocalDateTime.now(), LogLevel.INFO, config.logName, "日志系统已关闭")
        targets.forEach { it.write(record, LogFormatter.format(record)) }
        targets.forEach { it.close() }
    }
}
