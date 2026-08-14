package org.example

import java.util.Properties

/**
 * 业务层配置：从 classpath 的 application.properties 读取。
 * 属性缺失时回退到内置默认值，保证程序开箱即跑。
 */
class AppConfig private constructor(private val values: Properties) {

    val messageMaxLength: Int get() = values.getProperty("message.max-length", "500").toInt()

    companion object {
        fun load(): AppConfig {
            val properties = Properties().apply {
                AppConfig::class.java.getResourceAsStream("/application.properties")?.use { load(it) }
            }
            return AppConfig(properties)
        }
    }
}
