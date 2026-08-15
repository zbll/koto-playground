package org.example.web.binder

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * JSON 请求体解析器：兜底处理 JSON 及未匹配到其他格式的 Content-Type。
 *
 * 职责：用 Jackson 把 JSON 请求体解析为字段 Map；空白请求体解析为空 Map。
 *
 * 使用场景：作为 [BodyParser] 分派链的兜底实现（supports 恒为 true），
 * 所有未匹配到 form-urlencoded / multipart 的 Content-Type 都按 JSON 处理。
 *
 * 注意：
 * - 底层复用同一个 Jackson [ObjectMapper] 实例，该实例在配置完成后可安全地并发读取；
 * - 解析失败抛 [RequestBindingException]，由框架转为 400。
 */
class JsonBodyParser : BodyParser {

    private val objectMapper = ObjectMapper()

    /** 兜底解析器：支持所有 Content-Type */
    override fun supports(contentType: String): Boolean = true

    /**
     * 把 JSON 请求体解析为字段 Map。
     *
     * @param bodyBytes 请求体原始字节，按 UTF-8 解码
     * @param contentType 请求头 Content-Type（本实现不依赖其内容）
     * @return 字段 Map；空白请求体返回空 Map，fileBytes 恒为 0
     * @throws RequestBindingException 请求体不是合法的 JSON 时
     */
    override fun parse(bodyBytes: ByteArray, contentType: String): ParsedBody {
        val body = bodyBytes.toString(Charsets.UTF_8)
        val values = if (body.isBlank()) {
            emptyMap()
        } else {
            try {
                objectMapper.readValue(body, object : TypeReference<Map<String, Any?>>() {})
            } catch (e: Exception) {
                throw RequestBindingException("请求体不是合法的 JSON")
            }
        }
        return ParsedBody(values, 0)
    }
}
