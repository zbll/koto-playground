package org.example.web.binder

import java.net.URLDecoder

/**
 * application/x-www-form-urlencoded 请求体解析器。
 *
 * 职责：解析 key=value&key2=value2 形式的表单请求体，返回字段 Map；
 * 表单请求不含文件字段，故 [ParsedBody.fileBytes] 恒为 0。
 *
 * 使用场景：框架按 Content-Type 分派时自动选用；伴生对象的 [parsePairs] / [parseQuery]
 * 同时用于解析 URL query string。
 *
 * 注意：字段值按 UTF-8 做 URL 解码，重复键后者覆盖前者。
 */
class FormBodyParser : BodyParser {

    /** 仅当 Content-Type 包含 application/x-www-form-urlencoded 时处理 */
    override fun supports(contentType: String): Boolean =
        contentType.contains("application/x-www-form-urlencoded")

    /**
     * 把请求体字节按 UTF-8 解码后解析为字段 Map。
     *
     * @param bodyBytes 请求体原始字节
     * @param contentType 请求头 Content-Type（本实现不依赖其内容）
     * @return 解析结果，values 为字段 Map，fileBytes 恒为 0
     */
    override fun parse(bodyBytes: ByteArray, contentType: String): ParsedBody =
        ParsedBody(parsePairs(bodyBytes.toString(Charsets.UTF_8)), 0)

    companion object {
        /**
         * 解析 key=value&key2=value2 形式的字段串（form 请求体 / query string 通用）。
         *
         * 对每个键值对做 URL 解码；不含 = 的片段被忽略。
         *
         * @param raw 原始字段串，如 "a=1&b=2"
         * @return 解析后的键值对 Map；空串返回空 Map
         */
        fun parsePairs(raw: String): Map<String, String> =
            raw.split("&").mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq < 0) return@mapNotNull null
                val key = URLDecoder.decode(part.substring(0, eq), Charsets.UTF_8)
                val value = URLDecoder.decode(part.substring(eq + 1), Charsets.UTF_8)
                key to value
            }.toMap()

        /**
         * 解析 URL query string；为空返回空 Map。
         *
         * @param rawQuery URL 的原始查询串（如 "page=1&size=10"），可为 null 或空白
         * @return 解析后的键值对 Map；null 或空白时返回空 Map
         */
        fun parseQuery(rawQuery: String?): Map<String, String> =
            if (rawQuery.isNullOrBlank()) emptyMap() else parsePairs(rawQuery)
    }
}
