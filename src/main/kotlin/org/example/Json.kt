package org.example

import org.example.model.Message

/**
 * 手写的最小 JSON 工具，仅用于本服务固定格式的扁平对象。
 * 边界：只支持 `"字段": "字符串值"`，且值不含双引号和转义序列；非通用 JSON 解析器。
 */
object Json {

    /**
     * 从扁平 JSON 中提取指定字符串字段的值。
     * 字段缺失时返回 null。
     */
    fun extractField(body: String, field: String): String? {
        val regex = Regex(""""$field"\s*:\s*"([^"]*)"""")
        return regex.find(body)?.groupValues?.get(1)
    }

    /** 把留言列表编码为 JSON 数组，如 `[{"id":1,"text":"a"}]` */
    fun messagesToJson(messages: List<Message>): String =
        messages.joinToString(prefix = "[", postfix = "]", separator = ",") { m ->
            """{"id":${m.id},"text":"${m.text}"}"""
        }
}
