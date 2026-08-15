package org.example.web.binder

/**
 * multipart/form-data 请求体解析器：普通字段返回 String，文件 part 返回 [UploadedFile]。
 *
 * 职责：解析 multipart 请求体为字段 Map，并对每个文件单独校验大小上限；
 * 累计文件字节供 [RequestBinder] 在判定请求体大小上限时剔除。
 *
 * 实现要点：用 ISO-8859-1 无损转字符串做边界定位，内容段再还原原始字节，
 * 避免二进制内容被文本解码损坏。
 *
 * 使用场景：框架按 Content-Type 分派时自动选用；文件大小上限由 [configure] 覆盖设置，
 * 未配置时使用 [DEFAULT_MAX_FILE_SIZE]。
 *
 * 注意：
 * - 请求缺 boundary 或文件超限时会分别抛 [RequestBindingException] / [RequestBodyTooLargeException]；
 * - [configure] 应在并发处理请求前调用（框架在 [WebServer.start] 时调用）。
 *
 * @param maxFileSize 单个文件大小上限（字节），可随后通过 [configure] 调整
 */
class MultipartBodyParser(
    private var maxFileSize: Int = DEFAULT_MAX_FILE_SIZE,
) : BodyParser {

    /** 仅当 Content-Type 包含 multipart/form-data 时处理 */
    override fun supports(contentType: String): Boolean =
        contentType.contains("multipart/form-data")

    /**
     * 把 multipart 请求体解析为字段 Map。
     *
     * 普通 part 的字段值为 String；带 filename 的 part 解析为 [UploadedFile]，
     * 并累加其字节数到 [ParsedBody.fileBytes]。
     *
     * @param bodyBytes 请求体原始字节（含 boundary 分隔）
     * @param contentType 请求头 Content-Type，需包含 boundary 参数
     * @return 字段 Map 与文件字节总量
     * @throws RequestBindingException Content-Type 缺少 boundary 时
     * @throws RequestBodyTooLargeException 某个文件超过大小上限时
     */
    override fun parse(bodyBytes: ByteArray, contentType: String): ParsedBody {
        val boundary = extractBoundary(contentType)
        val latin = bodyBytes.toString(Charsets.ISO_8859_1)
        var fileBytes = 0
        val values = latin.split("--$boundary")
            .drop(1) // 第一个分隔符前的内容为空
            .mapNotNull { rawPart ->
                if (rawPart.startsWith("--")) return@mapNotNull null // 结束标记 --boundary--
                val part = rawPart.removePrefix("\r\n")
                val headerEnd = part.indexOf("\r\n\r\n")
                if (headerEnd < 0) return@mapNotNull null
                val header = part.substring(0, headerEnd)
                val name = extractFieldName(header) ?: return@mapNotNull null
                val valueBytes = part.substring(headerEnd + 4)
                    .removeSuffix("\r\n")
                    .toByteArray(Charsets.ISO_8859_1) // 无损还原原始字节
                if (header.contains("filename=", ignoreCase = true)) {
                    if (valueBytes.size > maxFileSize) {
                        throw RequestBodyTooLargeException("文件 $name 超过大小上限 $maxFileSize 字节")
                    }
                    fileBytes += valueBytes.size
                    name to UploadedFile(
                        filename = extractFileName(header) ?: "",
                        contentType = extractPartContentType(header),
                        bytes = valueBytes,
                    )
                } else {
                    name to valueBytes.toString(Charsets.UTF_8)
                }
            }
            .toMap()
        return ParsedBody(values, fileBytes)
    }

    /**
     * 配置单个文件大小上限。
     *
     * 应在并发处理请求前调用；框架在 WebServer.start 时统一配置。
     *
     * @param maxFileSize 单个文件大小上限（字节）
     */
    fun configure(maxFileSize: Int) {
        this.maxFileSize = maxFileSize
    }

    /** 从 Content-Type 头提取 multipart boundary；缺失抛 [RequestBindingException] */
    private fun extractBoundary(contentType: String): String =
        contentType.split(';').map { it.trim() }
            .firstOrNull { it.startsWith("boundary=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"')
            ?: throw RequestBindingException("multipart/form-data 缺少 boundary")

    /** 从 part 头部解析字段名：Content-Disposition: form-data; name="field1"；缺失返回 null */
    private fun extractFieldName(header: String): String? =
        Regex("""name="([^"]*)"""").find(header)?.groupValues?.get(1)

    /** 从 part 头部解析文件名：filename="a.txt"；缺失返回 null */
    private fun extractFileName(header: String): String? =
        Regex("""filename="([^"]*)"""").find(header)?.groupValues?.get(1)

    /** 从 part 头部解析 Content-Type；缺失返回空串 */
    private fun extractPartContentType(header: String): String {
        val line = header.split("\r\n").firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }
            ?: return ""
        return line.substringAfter(':').trim()
    }

    companion object {
        /** 默认单个文件大小上限：500M */
        const val DEFAULT_MAX_FILE_SIZE = 500 * 1024 * 1024
    }
}
