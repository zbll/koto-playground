package org.example.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JwtCodecTest {

    private val jwt = JwtCodec("test-secret-for-unit-test-0123456789abcdef")

    @Test
    fun `create 后 verify 还原 userId 与 jti`() {
        val token = jwt.create(42L, "jti-1", 900)
        val claims = jwt.verify(token)

        assertTrue(claims != null, "合法 token 应校验通过")
        assertEquals(42L, claims?.userId)
        assertEquals("jti-1", claims?.jti)
    }

    @Test
    fun `verify 拒绝签名被篡改的 token`() {
        val token = jwt.create(42L, "jti-1", 900)
        val (h, p, s) = token.split(".")
        val tamperedSignature = if (s.startsWith("A")) "B" + s.substring(1) else "A" + s.substring(1)
        assertNull(jwt.verify("$h.$p.$tamperedSignature"))
    }

    @Test
    fun `verify 拒绝过期的 token`() {
        val token = jwt.create(42L, "jti-1", -1)
        assertNull(jwt.verify(token))
    }

    @Test
    fun `verify 拒绝结构非法的 token`() {
        assertNull(jwt.verify("not-a-jwt"))
        assertNull(jwt.verify("a.b"))
        assertNull(jwt.verify("a.b.c.d"))
    }

    @Test
    fun `不同密钥签发的 token 无法通过校验`() {
        val other = JwtCodec("another-secret-for-unit-test-0123456789")
        val token = jwt.create(42L, "jti-1", 900)
        assertNull(other.verify(token))
    }
}
