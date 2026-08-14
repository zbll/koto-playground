package com.utils

import java.time.LocalDateTime
import java.util.Properties
import kotlin.reflect.KClass

/** 全局日志配置 */
data class LogConfig(
    val minLevel: LogLevel = LogLevel.INFO,
    val logName: String = "com.utils",
    val targets: List<LogTarget> = listOf(
        ConsoleTarget(),
        FileTarget(DEFAULT_LOG_FILE),
    ),
) {
    companion object {
        const val DEFAULT_LOG_FILE = "logs/logger.log"
    }
}

/** 获取 Logger 的唯一入口，输出目标为工厂级共享，closeAll() 一次释放所有句柄 */
object LoggerFactory {

    private var config: LogConfig = LogConfig()
    private var targets: List<LogTarget> = config.targets

    /** 重新配置全局日志设置 */
    fun configure(config: LogConfig) {
        this.config = config
        this.targets = config.targets
    }

    /** 从 classpath 的 logger.properties 读取配置并初始化；缺省回退到内置默认 */
    fun configureDefault() {
        val props = Properties().apply {
            LoggerFactory::class.java.getResourceAsStream("/logger.properties")?.use { load(it) }
        }
        configure(
            LogConfig(
                minLevel = LogLevel.valueOf(props.getProperty("log.level", "INFO").uppercase()),
                logName = props.getProperty("log.name", "com.utils"),
                targets = listOf(
                    ConsoleTarget(),
                    FileTarget(props.getProperty("log.file", LogConfig.DEFAULT_LOG_FILE)),
                ),
            ),
        )
    }

    fun getLogger(
        name: String = config.logName,
        minLevel: LogLevel = config.minLevel,
    ): Logger = Logger(name, minLevel, targets)

    /** 用类的全限定名作为日志名称 */
    fun getLogger(clazz: KClass<*>, minLevel: LogLevel = config.minLevel): Logger =
        getLogger(clazz.java.name, minLevel)

    /**
     * 关闭日志系统：先向所有目标写入一条明确的关闭日志，再释放资源（如文件句柄）。
     * 关闭日志不经过级别过滤，保证总会落盘。
     */
    fun closeAll() {
        val record = LogRecord(LocalDateTime.now(), LogLevel.INFO, config.logName, "日志系统已关闭")
        targets.forEach { it.write(record, LogFormatter.format(record)) }
        targets.forEach { it.close() }
    }
}
