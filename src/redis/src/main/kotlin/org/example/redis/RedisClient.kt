package org.example.redis

import redis.clients.jedis.JedisPool
import redis.clients.jedis.JedisPoolConfig
import java.util.Properties

/** Redis 连接参数，由使用方从配置构造 */
data class RedisConfig(
    val host: String,
    val port: Int,
    val database: Int = 0,
) {
    companion object {
        private const val DEFAULT_FILE = "redis.properties"

        /** 读取默认配置 redis.properties */
        fun load(): RedisConfig = load("")

        /**
         * 读取指定名字的配置：load("cache") 对应 redis-cache.properties，
         * 支持多套 Redis 连接配置。name 为空时读取默认文件。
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
 * JedisPool 连接池封装：基础 string 操作。
 * 只做连接与命令封装，不绑业务；后续缓存等由使用方组合。
 */
class RedisClient(private val config: RedisConfig = RedisConfig.load()) : AutoCloseable {

    private val pool = JedisPool(
        JedisPoolConfig(),
        config.host,
        config.port,
        DEFAULT_TIMEOUT_MS,
        DEFAULT_TIMEOUT_MS,
        null, // password（本地无密码）
        config.database,
        null, // clientName
    )

    fun set(key: String, value: String): String = pool.resource.use { it.set(key, value) }

    fun get(key: String): String? = pool.resource.use { it.get(key) }

    fun delete(key: String): Long = pool.resource.use { it.del(key) }

    fun ping(): String = pool.resource.use { it.ping() }

    override fun close() {
        pool.close()
    }

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 2000
    }
}
