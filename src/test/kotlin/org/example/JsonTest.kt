package org.example

import org.example.model.Message
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JsonTest {

    @Test
    fun `extractField 提取指定字符串字段`() {
        assertEquals("你好", Json.extractField("""{"message":"你好","other":1}""", "message"))
    }

    @Test
    fun `extractField 字段缺失返回 null`() {
        assertNull(Json.extractField("""{"foo":"bar"}""", "message"))
    }

    @Test
    fun `messagesToJson 输出数组格式`() {
        val json = Json.messagesToJson(listOf(Message(1, "a"), Message(2, "b")))
        assertEquals("""[{"id":1,"text":"a"},{"id":2,"text":"b"}]""", json)
    }
}
