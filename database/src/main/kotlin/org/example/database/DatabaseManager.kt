package org.example.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.example.logger.LoggerFactory
import java.sql.Connection
import java.sql.SQLException
import java.util.Properties

/**
 * 数据库连接参数，封装 JDBC 连接所需的 URL、账号、密码与连接池大小。
 *
 * 通常无需手工构造：使用伴生对象 [DatabaseConfig.load]（默认配置）或
 * `load(name)`（按名字加载多套配置）即可从 classpath 的 properties 文件读取；
 * 若配置来源特殊，也可由使用方直接构造本类。
 *
 * 典型用法：
 * ```
 * val config = DatabaseConfig.load("orders") // 读取 database-orders.properties
 * val manager = DatabaseManager(config)
 * ```
 *
 * @property url JDBC 连接 URL
 * @property user 数据库用户名
 * @property password 数据库密码
 * @property maxPoolSize 连接池最大连接数，默认 10
 */
data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
    val maxPoolSize: Int = 10,
) {
    companion object {
        /** 默认配置文件相对 classpath 根路径的文件名 */
        private const val DEFAULT_FILE = "database.properties"

        /**
         * 读取默认配置文件 database.properties 并构造 [DatabaseConfig]。
         *
         * 等价于 `load("")`，即按空名字加载时的行为。
         *
         * @return 从默认配置解析出的 [DatabaseConfig]
         */
        fun load(): DatabaseConfig = load("")

        /**
         * 按名字加载多套数据库连接配置，实现"一套代码、多套数据库"。
         *
         * 文件命名规则：`load("orders")` 读取 classpath 根路径下的
         * `database-orders.properties`；`name` 为空白时回退到默认文件
         * `database.properties`。
         *
         * 配置文件为标准 Properties 格式，支持的键及其默认值：
         * - `db.url`：JDBC URL，默认 `jdbc:mysql://127.0.0.1:3306/koto_playground`
         *   （已包含 useSSL=false、characterEncoding=utf8 等常用参数）
         * - `db.user`：用户名，默认 `root`
         * - `db.password`：密码，默认 `123456`
         *
         * 配置文件缺失或某个键缺失时静默使用默认值，不会抛出异常。
         *
         * @param name 配置文件名字后缀；空白时读取默认文件
         * @return 从对应配置解析出的 [DatabaseConfig]
         * @throws java.io.IOException 配置文件存在但读取/解析失败时抛出
         */
        fun load(name: String): DatabaseConfig {
            // 按名字拼出配置文件名：orders -> database-orders.properties
            val fileName = if (name.isBlank()) DEFAULT_FILE else "database-$name.properties"
            val props = Properties().apply {
                // 从 classpath 读取配置文件；资源不存在时返回 null，安全跳过，全部使用默认值
                DatabaseConfig::class.java.getResourceAsStream("/$fileName")?.use { load(it) }
            }
            return DatabaseConfig(
                url = props.getProperty(
                    "db.url",
                    "jdbc:mysql://127.0.0.1:3306/koto_playground" +
                        "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8",
                ),
                user = props.getProperty("db.user", "root"),
                password = props.getProperty("db.password", "123456"),
            )
        }
    }
}

/**
 * HikariCP 连接池 + Exposed 数据库入口的统一封装。
 *
 * 职责与边界：
 * - 只负责连接管理（创建连接池、分发 JDBC 连接、提供 Exposed 入口），
 *   不绑定任何业务表；数据访问推荐通过 [exposedDatabase] 使用 Exposed 类型安全 DSL，
 *   或通过 [connection] 直接使用 JDBC。
 * - 默认配置来自 [DatabaseConfig.load]，也可在构造时传入自定义 [DatabaseConfig]
 *   以支持多套数据库。
 *
 * 典型用法：
 * ```
 * DatabaseManager().use { manager ->
 *     val db = manager.exposedDatabase   // Exposed DSL 查询入口
 *     val conn = manager.connection()    // 或直接使用 JDBC
 *     // 业务逻辑……
 * }
 * ```
 *
 * 注意事项：
 * - 资源释放：本类实现 [AutoCloseable]，使用完毕后务必调用 [close] 关闭底层
 *   连接池（推荐用 `use` 块自动释放），否则会泄漏数据库连接。
 * - 线程安全：底层 HikariCP 连接池是线程安全的，[exposedDatabase] 与
 *   [connection] 可被多线程并发调用；但调用方取出的单个 [Connection]
 *   在关闭前不能跨线程共享。
 *
 * @property config 连接池配置，默认从 classpath 的 database.properties 读取
 */
class DatabaseManager(private val config: DatabaseConfig = DatabaseConfig.load()) : AutoCloseable {

    private val logger = LoggerFactory.getLogger("database")

    /** HikariCP 数据源，构造时即建立连接池；初始化失败记录日志并向上抛出 */
    private val dataSource = try {
        HikariDataSource(
            HikariConfig().apply {
                // 将 DatabaseConfig 的连接信息映射为 HikariCP 配置
                jdbcUrl = config.url
                username = config.user
                password = config.password
                maximumPoolSize = config.maxPoolSize
            },
        ).also { logger.info { "数据库连接池已初始化：${config.url}" } }
    } catch (e: Exception) {
        logger.error { "数据库连接池初始化失败：${e.message}" }
        throw e
    }

    /**
     * Exposed 数据库入口，供 Exposed 类型安全 DSL 使用。
     *
     * 底层复用本实例持有的 HikariCP 连接池，无需单独关闭，随 [close] 一起释放。
     */
    val exposedDatabase: org.jetbrains.exposed.sql.Database =
        org.jetbrains.exposed.sql.Database.connect(dataSource)

    /**
     * 从连接池取一个 JDBC [Connection]，供直接使用 JDBC 的场景。
     *
     * 前置条件与副作用：每次调用都会从连接池借用一个新连接；返回的连接
     * 使用完毕后必须调用其 `close()` 归还给连接池（而不是关闭数据源本身）。
     * 单个连接在关闭前不能跨线程共享。
     *
     * @return 一个可用的 JDBC 连接
     * @throws java.sql.SQLException 连接池暂无可分配连接或创建连接失败时抛出
     */
    fun connection(): Connection = try {
        dataSource.connection
    } catch (e: SQLException) {
        logger.error { "获取数据库连接失败：${e.message}" }
        throw e
    }

    /**
     * 关闭底层 HikariCP 连接池，释放所有数据库连接资源。
     *
     * 关闭后本实例不可再使用；HikariCP 保证重复调用是安全的（幂等）。
     * 建议通过 `use` 块调用，确保异常路径下也能正确释放资源。
     */
    override fun close() {
        logger.info { "数据库连接池已关闭" }
        dataSource.close()
    }
}
