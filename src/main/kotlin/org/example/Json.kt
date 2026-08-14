package org.example

import com.fasterxml.jackson.databind.ObjectMapper
import org.example.model.Message

/**
 * 留言响应的 JSON 编码，基于 Jackson 序列化，自动处理转义。
 */
object Json {

    private val mapper = ObjectMapper()

    /** 把留言列表编码为 JSON 数组，如 `[{"id":1,"text":"a"}]` */
    fun messagesToJson(messages: List<Message>): String = mapper.writeValueAsString(messages)

    /** 把单条留言编码为 JSON 对象，如 `{"id":1,"text":"a"}` */
    fun messageToJson(message: Message): String = mapper.writeValueAsString(message)
}
