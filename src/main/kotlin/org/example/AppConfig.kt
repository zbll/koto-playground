package org.example

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * 统一应用配置：读取 config/application.properties。
 * 文件或属性缺失时回退到内置默认值，保证程序开箱即跑。
 */
class AppConfig private constructor(private val values: Properties) {

    val serverPort: Int get() = values.getProperty("server.port", "8080").toInt()
    val messageMaxLength: Int get() = values.getProperty("message.max-length", "500").toInt()
    val logLevelName: String get() = values.getProperty("log.level", "INFO")
    val logFile: String get() = values.getProperty("log.file", "logs/logger.log")
    val logName: String get() = values.getProperty("log.name", "http-server")
    val logMaxBodyLength: Int get() = values.getProperty("log.max-body-length", "500").toInt()

    companion object {
        private const val CONFIG_FILE = "config/application.properties"

        /** 从项目根目录的 config/application.properties 加载配置 */
        fun load(): AppConfig {
            val properties = Properties()
            val path = Path.of(CONFIG_FILE)
            if (Files.exists(path)) {
                Files.newInputStream(path).use { properties.load(it) }
            }
            return AppConfig(properties)
        }
    }
}
