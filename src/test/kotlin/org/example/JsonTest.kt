package org.example

import org.example.model.Message
import kotlin.test.Test
import kotlin.test.assertEquals

class JsonTest {

    @Test
    fun `messagesToJson 输出数组格式`() {
        val json = Json.messagesToJson(listOf(Message(1, "a"), Message(2, "b")))
        assertEquals("""[{"id":1,"text":"a"},{"id":2,"text":"b"}]""", json)
    }

    @Test
    fun `messagesToJson 转义特殊字符产出合法 JSON`() {
        val json = Json.messagesToJson(listOf(Message(1, "a\"b\nc")))
        assertEquals("""[{"id":1,"text":"a\"b\nc"}]""", json)
    }

    @Test
    fun `messageToJson 输出单条对象格式`() {
        assertEquals("""{"id":1,"text":"a"}""", Json.messageToJson(Message(1, "a")))
    }
}
