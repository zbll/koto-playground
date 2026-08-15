package org.example.redis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 连本地 Redis（127.0.0.1:6379）的集成测试 */
class RedisClientTest {

    @Test
    fun `set 后 get 返回同值`() {
        RedisClient().use { redis ->
            val key = "test:set:${System.nanoTime()}"
            redis.set(key, "hello")
            assertEquals("hello", redis.get(key))
            redis.delete(key)
        }
    }

    @Test
    fun `delete 后 get 返回 null`() {
        RedisClient().use { redis ->
            val key = "test:del:${System.nanoTime()}"
            redis.set(key, "v")
            redis.delete(key)
            assertNull(redis.get(key))
        }
    }

    @Test
    fun `ping 返回 PONG`() {
        RedisClient().use { redis ->
            assertEquals("PONG", redis.ping())
        }
    }

    @Test
    fun `load 指定名字读取对应配置文件`() {
        val config = RedisConfig.load("test")
        assertEquals("test-redis", config.host)
        assertEquals(6380, config.port)
        assertEquals(1, config.database)
    }
}
