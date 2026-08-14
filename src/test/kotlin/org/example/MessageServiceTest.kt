package org.example

import org.example.repository.MessageRepository
import org.example.service.MessageService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MessageServiceTest {

    private val service = MessageService(MessageRepository())

    @Test
    fun `addMessage 正常返回并去除首尾空白`() {
        val message = service.addMessage("  你好  ")
        assertEquals(1, message.id)
        assertEquals("你好", message.text)
    }

    @Test
    fun `空或空白文本抛异常`() {
        assertFailsWith<IllegalArgumentException> { service.addMessage("") }
        assertFailsWith<IllegalArgumentException> { service.addMessage("   ") }
    }

    @Test
    fun `超长文本抛异常`() {
        assertFailsWith<IllegalArgumentException> { service.addMessage("x".repeat(501)) }
    }

    @Test
    fun `listMessages 按加入顺序返回`() {
        service.addMessage("a")
        service.addMessage("b")
        assertEquals(listOf("a", "b"), service.listMessages().map { it.text })
        assertEquals(2, service.count())
    }
}
