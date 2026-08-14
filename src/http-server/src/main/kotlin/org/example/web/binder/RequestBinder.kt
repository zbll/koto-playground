package org.example.web.binder

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpExchange
import org.example.web.annotation.RequestField
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.net.URLDecoder
import kotlin.jvm.internal.DefaultConstructorMarker

/** 请求绑定失败异常：Router 捕获后转 400 */
class RequestBindingException(message: String) : RuntimeException(message)

/**
 * 请求体绑定器：按 Content-Type 解析请求体（JSON / form-urlencoded / multipart/form-data）为字段 Map，
 * 再按 DTO 构造器参数上的 @RequestField 注解绑定，支持嵌套对象与 List。
 */
object RequestBinder {

    private val objectMapper = ObjectMapper()

    /** 默认请求体（非文件部分）大小上限：5M；单文件上限：500M */
    private const val DEFAULT_MAX_BODY_BYTES = 5 * 1024 * 1024
    private const val DEFAULT_MAX_FILE_SIZE = 500 * 1024 * 1024

    /** 请求体（非文件部分）大小上限与单文件大小上限；WebServer 启动时按配置设置，未配置时用默认 */
    private var maxBodyBytes: Int = DEFAULT_MAX_BODY_BYTES
    private var maxFileSize: Int = DEFAULT_MAX_FILE_SIZE

    /** 配置请求体（非文件部分）与单个文件的大小上限 */
    fun configure(maxBodyBytes: Int, maxFileSize: Int) {
        this.maxBodyBytes = maxBodyBytes
        this.maxFileSize = maxFileSize
    }

    fun <T : Any> bind(exchange: HttpExchange, clazz: Class<T>): T {
        val bodyBytes = exchange.requestBody.readBytes()
        val contentType = exchange.requestHeaders.getFirst("Content-Type") ?: ""
        val parsed = parseValues(bodyBytes, contentType)
        // 请求体大小判定剔除文件：非文件部分（总字节 - 文件字节）超过上限拒绝
        val nonFileBytes = bodyBytes.size - parsed.fileBytes
        if (nonFileBytes > maxBodyBytes) {
            throw RequestBodyTooLargeException("请求体超过大小上限 $maxBodyBytes 字节")
        }
        return bindFromMap(parsed.values, clazz)
    }

    /** 从 URL query string 绑定单个简单类型参数；required 且缺失抛异常，否则返回 null */
    fun <T : Any> bindQuery(exchange: HttpExchange, name: String, required: Boolean, clazz: Class<T>): T? {
        val value = parseQuery(exchange.requestURI.rawQuery)[name]
        if (value == null) {
            if (required) throw RequestBindingException("缺少必填参数 $name")
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return convert(value, clazz, name) as T
    }

    /** 从字段 Map 绑定到 DTO；嵌套对象递归复用 */
    private fun <T : Any> bindFromMap(values: Map<String, Any?>, clazz: Class<T>): T {
        val constructor = clazz.declaredConstructors
            .filter { it.parameterTypes.none { p -> p == DefaultConstructorMarker::class.java } }
            .firstOrNull() ?: throw RequestBindingException("${clazz.simpleName} 没有可绑定的构造器")
        constructor.isAccessible = true
        val genericTypes = constructor.genericParameterTypes
        val args = constructor.parameterAnnotations.mapIndexed { index, annotations ->
            val field = annotations.filterIsInstance<RequestField>().firstOrNull()
                ?: throw RequestBindingException("参数 ${constructor.parameterTypes[index].simpleName} 缺少 @RequestField 注解")
            val value = values[field.value]
            if (field.required && value == null) {
                throw RequestBindingException("缺少必填字段 ${field.value}")
            }
            convert(value, genericTypes[index], field.value)
        }
        @Suppress("UNCHECKED_CAST")
        return constructor.newInstance(*args.toTypedArray()) as T
    }

    /** 解析结果：字段值 Map + 文件字节总量（用于剔除文件后判定请求体大小） */
    private data class ParsedBody(val values: Map<String, Any?>, val fileBytes: Int)

    private fun parseValues(bodyBytes: ByteArray, contentType: String): ParsedBody = when {
        contentType.contains("application/x-www-form-urlencoded") ->
            ParsedBody(parseForm(bodyBytes.toString(Charsets.UTF_8)), 0)
        contentType.contains("multipart/form-data") -> parseMultipart(bodyBytes, contentType)
        else -> ParsedBody(parseJson(bodyBytes.toString(Charsets.UTF_8)), 0)
    }

    private fun parseJson(body: String): Map<String, Any?> =
        if (body.isBlank()) {
            emptyMap()
        } else {
            try {
                objectMapper.readValue(body, object : TypeReference<Map<String, Any?>>() {})
            } catch (e: Exception) {
                throw RequestBindingException("请求体不是合法的 JSON")
            }
        }

    private fun parseForm(body: String): Map<String, Any?> = parsePairs(body)

    /** 解析 URL query string；为空返回空 Map */
    private fun parseQuery(rawQuery: String?): Map<String, String> =
        if (rawQuery.isNullOrBlank()) emptyMap() else parsePairs(rawQuery)

    /** 解析 key=value&key2=value2 形式的字段串（form 请求体 / query string 通用） */
    private fun parsePairs(raw: String): Map<String, String> =
        raw.split("&").mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq < 0) return@mapNotNull null
            val key = URLDecoder.decode(part.substring(0, eq), Charsets.UTF_8)
            val value = URLDecoder.decode(part.substring(eq + 1), Charsets.UTF_8)
            key to value
        }.toMap()

    /**
     * 解析 multipart/form-data 请求体：按 boundary 分割各 part。
     * 普通字段返回 String，文件 part（Content-Disposition 带 filename）返回 UploadedFile。
     * 每个文件单独校验大小上限；累计文件字节供请求体大小判定剔除。
     * 用 ISO-8859-1 无损转字符串做边界定位，内容段再还原原始字节，避免二进制被文本解码损坏。
     */
    private fun parseMultipart(bodyBytes: ByteArray, contentType: String): ParsedBody {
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

    /** 从 Content-Type 头提取 multipart boundary */
    private fun extractBoundary(contentType: String): String =
        contentType.split(';').map { it.trim() }
            .firstOrNull { it.startsWith("boundary=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"')
            ?: throw RequestBindingException("multipart/form-data 缺少 boundary")

    /** 从 part 头部解析字段名：Content-Disposition: form-data; name="field1" */
    private fun extractFieldName(header: String): String? =
        Regex("""name="([^"]*)"""").find(header)?.groupValues?.get(1)

    /** 从 part 头部解析文件名：filename="a.txt" */
    private fun extractFileName(header: String): String? =
        Regex("""filename="([^"]*)"""").find(header)?.groupValues?.get(1)

    /** 从 part 头部解析 Content-Type；缺失返回空串 */
    private fun extractPartContentType(header: String): String {
        val line = header.split("\r\n").firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }
            ?: return ""
        return line.substringAfter(':').trim()
    }

    /** 按目标类型递归转换值 */
    private fun convert(value: Any?, type: Type, fieldName: String): Any? {
        if (value == null) return null
        return when (type) {
            is ParameterizedType -> convertList(value, type, fieldName)
            is Class<*> -> convertClass(value, type, fieldName)
            else -> value
        }
    }

    /** 参数化类型：支持 List<T>，元素递归转换（对象套数组 / 数组套对象 / 数组套数组） */
    private fun convertList(value: Any?, type: ParameterizedType, fieldName: String): Any? {
        val raw = type.rawType
        if (raw != List::class.java) {
            throw RequestBindingException("字段 $fieldName 只支持 List 类型")
        }
        if (value !is List<*>) {
            throw RequestBindingException("字段 $fieldName 应为数组")
        }
        val elementType = type.actualTypeArguments.firstOrNull()
            ?: throw RequestBindingException("字段 $fieldName 缺少泛型元素类型")
        return value.map { convert(it, elementType, fieldName) }
    }

    /** 基本类型转换或嵌套 DTO 绑定 */
    private fun convertClass(value: Any?, type: Class<*>, fieldName: String): Any? {
        if (type.isInstance(value)) return value
        return when {
            type == String::class.java -> value.toString()
            type == Int::class.java || type == java.lang.Integer::class.java ->
                parseNumber(value.toString(), fieldName) { it.toInt() }
            type == Long::class.java || type == java.lang.Long::class.java ->
                parseNumber(value.toString(), fieldName) { it.toLong() }
            type == Boolean::class.java || type == java.lang.Boolean::class.java ->
                parseBoolean(value.toString(), fieldName)
            isDto(type) -> bindNested(value, type, fieldName)
            else -> throw RequestBindingException("字段 $fieldName 类型不匹配")
        }
    }

    /** 嵌套对象：值必须是 Map，递归绑定 */
    private fun bindNested(value: Any?, type: Class<*>, fieldName: String): Any {
        if (value !is Map<*, *>) {
            throw RequestBindingException("字段 $fieldName 应为对象")
        }
        @Suppress("UNCHECKED_CAST")
        return bindFromMap(value as Map<String, Any?>, type)
    }

    /** 判定是否为 DTO：存在构造器参数带 @RequestField 注解 */
    private fun isDto(type: Class<*>): Boolean =
        type.declaredConstructors.any { ctor ->
            ctor.parameterTypes.none { it == DefaultConstructorMarker::class.java } &&
                ctor.parameterAnnotations.any { anns -> anns.any { it is RequestField } }
        }

    private fun parseNumber(raw: String, fieldName: String, parse: (String) -> Any): Any =
        try {
            parse(raw)
        } catch (e: NumberFormatException) {
            throw RequestBindingException("字段 $fieldName 不是合法数字")
        }

    private fun parseBoolean(raw: String, fieldName: String): Boolean =
        when (raw.lowercase()) {
            "true" -> true
            "false" -> false
            else -> throw RequestBindingException("字段 $fieldName 不是合法布尔值")
        }
}
