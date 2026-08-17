package org.example.service

import org.example.model.TokenPair
import org.example.redis.RedisClient
import org.example.security.JwtCodec
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

/**
 * 双 token 服务：签发、校验、刷新、吊销。
 *
 * access token 为 JWT（无状态，短时效）；refresh token 为随机串，存 Redis 并带 TTL。
 * 注销时把仍在有效期内的 access token 的 jti 写入 Redis 黑名单，实现 access 立即失效；
 * 刷新采用「旋转」——删除旧 refresh 并签发新 refresh，防重放。
 *
 * 本类由 main 手动构造并注入容器（构造器含配置值，不适合注解扫描装配）。
 */
class TokenService(
    private val redis: RedisClient,
    private val jwt: JwtCodec,
    private val accessTtlSeconds: Long,
    private val refreshTtlSeconds: Long,
) {

    /** 为用户签发一对新 token，并把 refresh 写入 Redis */
    fun issue(userId: Long): TokenPair {
        val access = jwt.create(userId, randomToken(), accessTtlSeconds)
        val refresh = randomToken()
        redis.setex(refreshKey(refresh), refreshTtlSeconds, userId.toString())
        return TokenPair(access, refresh)
    }

    /** 校验 access token；有效且未被吊销时返回 userId，否则返回 null */
    fun verifyAccess(token: String): Long? {
        val claims = jwt.verify(token) ?: return null
        if (redis.exists(blacklistKey(claims.jti))) return null
        return claims.userId
    }

    /** 用 refresh token 换取新 token 对；无效/过期返回 null，成功后旧 refresh 作废 */
    fun refresh(refreshToken: String): TokenPair? {
        val key = refreshKey(refreshToken)
        val userId = redis.get(key)?.toLongOrNull() ?: return null
        redis.delete(key)
        return issue(userId)
    }

    /** 吊销：refresh 直接删除；access 若仍有效则写入黑名单（TTL = 剩余有效时长 + buffer） */
    fun revoke(accessToken: String?, refreshToken: String) {
        accessToken?.let { token ->
            val claims = jwt.verify(token)
            if (claims != null) {
                val remaining = claims.exp - Instant.now().epochSecond
                if (remaining > 0) {
                    // 加 buffer 覆盖时钟/取整偏差，确保黑名单覆盖 access 完整剩余有效期
                    redis.setex(blacklistKey(claims.jti), remaining + BLACKLIST_BUFFER_SECONDS, "1")
                }
            }
        }
        redis.delete(refreshKey(refreshToken))
    }

    private fun refreshKey(token: String) = "auth:refresh:$token"

    private fun blacklistKey(jti: String) = "auth:blacklist:$jti"

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object {
        /** 黑名单 TTL 的额外缓冲秒数，覆盖时钟/取整偏差 */
        private const val BLACKLIST_BUFFER_SECONDS = 60L
    }
}
