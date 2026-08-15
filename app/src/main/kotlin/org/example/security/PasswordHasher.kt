package org.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 密码哈希：PBKDF2WithHmacSHA256（JDK 自带，零第三方依赖），随机盐 + 固定迭代次数。
 *
 * 存储格式 `iterations:salt:hash`（salt/hash 为 Base64），携带迭代次数，
 * 便于未来提升安全强度时兼容旧记录。
 */
object PasswordHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    private val secureRandom = SecureRandom()

    /** 生成密码哈希，格式为 iterations:salt:hash（Base64） */
    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(password, salt, ITERATIONS)
        return "$ITERATIONS:${salt.toBase64()}:${hash.toBase64()}"
    }

    /** 校验密码是否匹配；存储格式非法或密码不匹配均返回 false */
    fun verify(password: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull() ?: return false
        val salt = parts[1].fromBase64() ?: return false
        val expected = parts[2].fromBase64() ?: return false
        val actual = pbkdf2(password, salt, iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

    private fun String.fromBase64(): ByteArray? = try {
        Base64.getDecoder().decode(this)
    } catch (e: IllegalArgumentException) {
        null
    }
}
