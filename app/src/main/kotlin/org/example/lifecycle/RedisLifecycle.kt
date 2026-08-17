package org.example.lifecycle

import org.example.logger.Logger
import org.example.redis.RedisClient

/**
 * Redis 生命周期：启动时验证连通，关闭时释放连接池。
 * 连接失败仅告警不阻塞启动。
 */
class RedisLifecycle(
    private val redis: RedisClient,
    private val logger: Logger,
) : Lifecycle {

    override fun start() {
        try {
            logger.info { "Redis 连接成功：${redis.ping()}" }
        } catch (e: Exception) {
            logger.error { "Redis 连接失败：${e.message}" }
        }
    }

    override fun stop() = redis.close()
}
