package org.example.security

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 校验通过的 JWT 载荷。
 *
 * @param userId 用户 id，来自 payload 的 sub 声明
 * @param jti JWT 唯一标识，用于 access token 黑名单
 * @param exp 过期时间（Unix 秒）
 */
data class JwtClaims(val userId: Long, val jti: String, val exp: Long)

/**
 * 极简 JWT 编解码：HMAC-SHA256 签名，零第三方依赖（仅用 Jackson 解析载荷）。
 *
 * 结构 `header.payload.signature`，Base64Url 无 padding；payload 含
 * sub（用户 id）、iat、exp、jti。签名比较用恒定时间 [MessageDigest.isEqual] 防时序攻击。
 */
class JwtCodec(secret: String) {

    private val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
    private val mapper = ObjectMapper()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val headerB64 = encode("""{"alg":"HS256","typ":"JWT"}""".toByteArray(Charsets.UTF_8))

    /** 签发 access token；payload 含 sub(userId)、iat、exp、jti */
    fun create(userId: Long, jti: String, ttlSeconds: Long): String {
        val now = Instant.now().epochSecond
        val payload: Map<String, Any> = mapOf(
            "sub" to userId.toString(),
            "iat" to now,
            "exp" to now + ttlSeconds,
            "jti" to jti,
        )
        val payloadB64 = encode(mapper.writeValueAsBytes(payload))
        val signature = hmac("$headerB64.$payloadB64")
        return "$headerB64.$payloadB64.${encode(signature)}"
    }

    /** 校验 token：验签 + 验过期；结构非法、签名不符或已过期均返回 null */
    fun verify(token: String): JwtClaims? {
        val parts = token.split(".")
        if (parts.size != 3) return null
        val (h, p, s) = parts
        val expected = hmac("$h.$p")
        val actual = decode(s) ?: return null
        if (!MessageDigest.isEqual(expected, actual)) return null
        val map = decode(p)?.let { bytes ->
            try {
                mapper.readValue(bytes, object : TypeReference<Map<String, Any>>() {})
            } catch (e: Exception) {
                null
            }
        } ?: return null
        val sub = map["sub"] as? String ?: return null
        val exp = (map["exp"] as? Number)?.toLong() ?: return null
        val jti = map["jti"] as? String ?: return null
        if (exp <= Instant.now().epochSecond) return null
        val userId = sub.toLongOrNull() ?: return null
        return JwtClaims(userId, jti, exp)
    }

    private fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    private fun decode(s: String): ByteArray? = try {
        decoder.decode(s)
    } catch (e: IllegalArgumentException) {
        null
    }

    /** Mac 实例非线程安全，每次签名新建实例（keySpec 为不可变对象，可安全共享） */
    private fun hmac(data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(keySpec)
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }
}
