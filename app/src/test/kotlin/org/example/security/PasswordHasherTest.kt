package org.example.security

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHasherTest {

    @Test
    fun `相同密码两次哈希结果不同且都能校验通过`() {
        val h1 = PasswordHasher.hash("secret123")
        val h2 = PasswordHasher.hash("secret123")

        assertNotEquals(h1, h2, "随机盐应使两次哈希结果不同")
        assertTrue(PasswordHasher.verify("secret123", h1))
        assertTrue(PasswordHasher.verify("secret123", h2))
    }

    @Test
    fun `verify 拒绝错误密码`() {
        val hash = PasswordHasher.hash("secret123")
        assertFalse(PasswordHasher.verify("wrong-pass", hash))
    }

    @Test
    fun `verify 拒绝非法存储格式`() {
        assertFalse(PasswordHasher.verify("secret123", "not-a-valid-format"))
        assertFalse(PasswordHasher.verify("secret123", "100000:@@@:###"))
    }
}
