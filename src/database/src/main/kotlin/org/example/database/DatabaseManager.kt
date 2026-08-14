package org.example.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import java.util.Properties

/** 数据库连接参数，由使用方从配置构造 */
data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
    val maxPoolSize: Int = 10,
) {
    companion object {
        /** 从 classpath 的 database.properties 读取连接参数，缺省回退到本地默认 */
        fun load(): DatabaseConfig {
            val props = Properties().apply {
                DatabaseConfig::class.java.getResourceAsStream("/database.properties")?.use { load(it) }
            }
            return DatabaseConfig(
                url = props.getProperty(
                    "db.url",
                    "jdbc:mysql://127.0.0.1:3306/learn_kotlin" +
                        "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8",
                ),
                user = props.getProperty("db.user", "root"),
                password = props.getProperty("db.password", "123456"),
            )
        }
    }
}

/**
 * HikariCP 连接池 + Exposed 入口的统一封装。
 * 只做连接管理，不绑业务表；后续数据访问可用 exposedDatabase 写类型安全 DSL。
 */
class DatabaseManager(private val config: DatabaseConfig = DatabaseConfig.load()) : AutoCloseable {

    private val dataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.url
            username = config.user
            password = config.password
            maximumPoolSize = config.maxPoolSize
        },
    )

    /** Exposed 数据库入口（DSL 查询用） */
    val exposedDatabase: org.jetbrains.exposed.sql.Database =
        org.jetbrains.exposed.sql.Database.connect(dataSource)

    /** 取一个 JDBC 连接（直接 JDBC 用） */
    fun connection(): Connection = dataSource.connection

    override fun close() {
        dataSource.close()
    }
}
