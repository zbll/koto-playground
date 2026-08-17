package org.example.redis

import org.example.logger.LoggerFactory
import redis.clients.jedis.JedisPool
import redis.clients.jedis.JedisPoolConfig
import redis.clients.jedis.exceptions.JedisException
import java.util.Properties

/**
 * Redis 连接参数，由使用方从配置构造。
 *
 * 职责：描述连接一台 Redis 服务所需的 host / port / database 三元组，供 [RedisClient] 建立连接池使用。
 *
 * 使用场景：
 * - 静态加载：调用 [RedisConfig.load] 从 classpath 下的 redis.properties 读取；
 * - 手动构造：直接传入各参数，适合需要程序化指定连接的场合。
 *
 * 典型用法：
 * ```
 * val config = RedisConfig(host = "127.0.0.1", port = 6379, database = 0)
 * ```
 *
 * 注意事项：所有属性均为不可变（val），实例可安全共享。
 */
data class RedisConfig(
    /** Redis 服务器主机地址，例如 "127.0.0.1" */
    val host: String,
    /** Redis 服务器端口，例如 6379 */
    val port: Int,
    /** Redis 逻辑数据库编号（默认 0，通常可取 0~15） */
    val database: Int = 0,
) {
    companion object {
        /** 默认配置文件文件名（classpath 根目录下的 redis.properties） */
        private const val DEFAULT_FILE = "redis.properties"

        /**
         * 读取默认配置 redis.properties 并构造 [RedisConfig]。
         *
         * @return 解析后的 [RedisConfig]；配置缺失的项使用默认值（见 [load]），不会返回 null
         */
        fun load(): RedisConfig = load("")

        /**
         * 读取指定名字的配置并构造 [RedisConfig]。
         *
         * 支持多套 Redis 连接配置：load("cache") 对应 classpath 下的 redis-cache.properties，
         * name 为空（或空白）时读取默认文件 redis.properties。
         *
         * 配置文件各键及默认值：
         * - redis.host：主机地址，默认 "127.0.0.1"
         * - redis.port：端口，默认 "6379"
         * - redis.database：逻辑库编号，默认 "0"
         *
         * 前置条件：对应配置文件需位于 classpath 根目录；若文件不存在，则全部回退到默认值。
         *
         * @param name 配置名，例如 "cache" 会读取 redis-cache.properties；为空时读取默认文件
         * @return 解析后的 [RedisConfig]
         */
        fun load(name: String): RedisConfig {
            val fileName = if (name.isBlank()) DEFAULT_FILE else "redis-$name.properties"
            val props = Properties().apply {
                RedisConfig::class.java.getResourceAsStream("/$fileName")?.use { load(it) }
            }
            return RedisConfig(
                host = props.getProperty("redis.host", "127.0.0.1"),
                port = props.getProperty("redis.port", "6379").toInt(),
                database = props.getProperty("redis.database", "0").toInt(),
            )
        }
    }
}

/**
 * JedisPool 连接池封装：提供基础 string 操作（set / get / delete / setex / exists / ping）。
 *
 * 职责：内部持有 [JedisPool] 连接池。每次命令执行时从池中借用一个 Jedis 连接，
 * 命令结束后立即归还；调用方无需关心连接的借还与关闭细节。
 * 只做连接与命令封装，不绑定业务；后续的缓存逻辑等由使用方在此基础上组合。
 *
 * 日志：通过 LoggerFactory 的 "redis" logger 记录连接池初始化、关闭及命令失败（正常路径不记录）。
 *
 * 使用场景：
 * - 以独立 Redis 服务作为 Key-Value 存储，仅需 string 读写与删除的场景；
 * - 需要复用连接池、避免每次命令都新建连接的开销时。
 *
 * 典型用法：
 * ```
 * val client = RedisClient(RedisConfig.load())
 * try {
 *     client.set("user:1", "{\"name\":\"张三\"}")
 *     val value = client.get("user:1")
 *     client.delete("user:1")
 * } finally {
 *     client.close()   // 释放连接池
 * }
 * ```
 * 或利用 [AutoCloseable] 特性：
 * ```
 * RedisClient(RedisConfig.load()).use { it.ping() }
 * ```
 *
 * 注意事项：
 * - 线程安全：底层 [JedisPool] 是线程安全的，多个线程可共享同一个 [RedisClient] 实例；
 *   本类每次操作都独立借还连接，不存在跨线程共享单个 Jedis 连接的问题。
 * - 资源释放：使用完毕后必须调用 [close]（或配合 [use]），否则会泄漏连接池资源。
 * - 超时：连接与读写超时均为 2000 毫秒，避免长时间阻塞。
 *
 * @param config Redis 连接配置；不传时默认读取 classpath 下的 redis.properties
 */
class RedisClient(private val config: RedisConfig = RedisConfig.load()) : AutoCloseable {

    private val logger = LoggerFactory.getLogger("redis")

    private val pool = try {
        JedisPool(
            JedisPoolConfig(),
            config.host,
            config.port,
            DEFAULT_TIMEOUT_MS,
            DEFAULT_TIMEOUT_MS,
            null, // password（本地无密码）
            config.database,
            null, // clientName
        ).also { logger.info { "Redis 连接池已初始化：${config.host}:${config.port}（database=${config.database}）" } }
    } catch (e: Exception) {
        logger.error { "Redis 连接池初始化失败：${e.message}" }
        throw e
    }

    /**
     * 设置指定 key 的字符串值（SET 命令）。
     *
     * @param key Redis 键名，不能为 null
     * @param value 要写入的字符串值，不能为 null
     * @return Redis 服务端返回的结果字符串，成功时通常为 "OK"
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun set(key: String, value: String): String = command("SET $key") { pool.resource.use { it.set(key, value) } }

    /**
     * 读取指定 key 的字符串值（GET 命令）。
     *
     * @param key Redis 键名，不能为 null
     * @return key 存在时返回对应的字符串值；key 不存在时返回 null
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun get(key: String): String? = command("GET $key") { pool.resource.use { it.get(key) } }

    /**
     * 删除指定 key（DEL 命令）。
     *
     * @param key 要删除的键名，不能为 null
     * @return 实际被删除的 key 数量；key 不存在时返回 0
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun delete(key: String): Long = command("DEL $key") { pool.resource.use { it.del(key) } }

    /**
     * 设置指定 key 的字符串值并同时设置过期时间（SETEX 命令）。
     *
     * @param key Redis 键名，不能为 null
     * @param seconds 过期秒数；到期后该 key 被自动删除
     * @param value 要写入的字符串值，不能为 null
     * @return Redis 服务端返回的结果字符串，成功时通常为 "OK"
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun setex(key: String, seconds: Long, value: String): String =
        command("SETEX $key") { pool.resource.use { it.setex(key, seconds, value) } }

    /**
     * 判断指定 key 是否存在（EXISTS 命令）。
     *
     * @param key Redis 键名，不能为 null
     * @return key 存在时返回 true，否则 false
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun exists(key: String): Boolean = command("EXISTS $key") { pool.resource.use { it.exists(key) } }

    /**
     * 检测与 Redis 服务的连通性（PING 命令）。
     *
     * @return 服务端正常响应时返回 "PONG"
     * @throws redis.clients.jedis.exceptions.JedisException 连接池借还或命令执行失败时抛出
     */
    fun ping(): String = command("PING") { pool.resource.use { it.ping() } }

    /**
     * 关闭连接池并释放全部底层连接。
     *
     * 副作用：调用后本实例不可再用于任何命令操作。
     * 建议通过 [use] 或 try-finally 保证资源在异常路径下也能释放。
     */
    override fun close() {
        logger.info { "Redis 连接池已关闭" }
        pool.close()
    }

    /** 执行 Redis 命令；命令失败记录日志后重新抛出（正常路径不记录） */
    private inline fun <T> command(operation: String, block: () -> T): T =
        try {
            block()
        } catch (e: JedisException) {
            logger.error { "Redis $operation 失败：${e.message}" }
            throw e
        }

    companion object {
        /** 连接与读写超时时间（毫秒） */
        private const val DEFAULT_TIMEOUT_MS = 2000
    }
}
