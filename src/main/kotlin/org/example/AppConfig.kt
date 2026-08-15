package org.example

import java.util.Properties

/**
 * 业务层配置：从 classpath 的 application.properties 读取。
 * 属性缺失时回退到内置默认值，保证程序开箱即跑。
 */
class AppConfig private constructor(private val values: Properties) {

    val messageMaxLength: Int get() = values.getProperty("message.max-length", "500").toInt()

    /** JWT 签名密钥（HMAC-SHA256），生产环境必须覆盖为强随机密钥（≥32 字节） */
    val jwtSecret: String get() = values.getProperty("auth.jwt-secret", "dev-secret-change-me-in-production-0123456789abcdef")

    /** access token 有效期（秒），默认 15 分钟 */
    val accessTokenTtlSeconds: Long get() = values.getProperty("auth.access-token-ttl", "900").toLong()

    /** refresh token 有效期（秒），默认 7 天 */
    val refreshTokenTtlSeconds: Long get() = values.getProperty("auth.refresh-token-ttl", "604800").toLong()

    companion object {
        fun load(): AppConfig {
            val properties = Properties().apply {
                AppConfig::class.java.getResourceAsStream("/application.properties")?.use { load(it) }
            }
            return AppConfig(properties)
        }
    }
}
