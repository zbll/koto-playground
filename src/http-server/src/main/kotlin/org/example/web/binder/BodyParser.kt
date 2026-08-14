package org.example.web.binder

/**
 * 请求体解析结果：字段值 Map + 文件字节总量（用于剔除文件后判定请求体大小）。
 *
 * @param values 解析出的字段 Map；普通字段值为 String，multipart 文件字段值为 [UploadedFile]
 * @param fileBytes 本次请求体中的文件字节总量；非 multipart 恒为 0，供调用方从总字节中剔除文件部分
 */
data class ParsedBody(val values: Map<String, Any?>, val fileBytes: Int)

/**
 * 请求体解析器接口。各 Content-Type 一个实现（JSON / form-urlencoded / multipart），
 * 由 [org.example.web.binder.RequestBinder] 按 Content-Type 多态分派。
 *
 * 职责：把原始请求体字节解析为统一的字段 Map，屏蔽不同编码格式之间的差异。
 *
 * 使用场景：框架内部使用；如需扩展自定义 Content-Type，可实现本接口并接入分派列表。
 *
 * 注意：
 * - 实现类通过 [supports] 匹配 Content-Type，未匹配到的格式最终由 [JsonBodyParser] 兜底；
 * - 解析失败时应抛 [RequestBindingException]（或 [RequestBodyTooLargeException]），由框架转成对应状态码。
 */
interface BodyParser {

    /**
     * 是否处理该 Content-Type。
     *
     * @param contentType 请求头 Content-Type 的原始值（可能含 charset、boundary 等参数）
     * @return true 表示当前解析器可处理该类型
     */
    fun supports(contentType: String): Boolean

    /**
     * 把请求体字节解析为字段 Map；multipart 解析需要 contentType 里的 boundary。
     *
     * @param bodyBytes 请求体原始字节
     * @param contentType 请求头 Content-Type 的原始值
     * @return 解析结果 [ParsedBody]：values 为字段 Map，fileBytes 为文件字节总量
     * @throws RequestBindingException Content-Type 非法或请求体格式不符合预期时
     * @throws RequestBodyTooLargeException 单个文件超过大小上限时（multipart）
     */
    fun parse(bodyBytes: ByteArray, contentType: String): ParsedBody
}
