package org.example.web.binder

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpExchange
import org.example.web.annotation.RequestField
import java.net.URLDecoder
import kotlin.jvm.internal.DefaultConstructorMarker

/** 请求绑定失败异常：Router 捕获后转 400 */
class RequestBindingException(message: String) : RuntimeException(message)

/**
 * 请求体绑定器：按 Content-Type 解析请求体（JSON / form-urlencoded）为字段 Map，
 * 再按 DTO 构造器参数上的 @RequestField 注解取字段并绑定。
 */
object RequestBinder {

    private val objectMapper = ObjectMapper()

    fun <T : Any> bind(exchange: HttpExchange, clazz: Class<T>): T {
        val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        val contentType = exchange.requestHeaders.getFirst("Content-Type") ?: ""
        val values = parseValues(body, contentType)

        val constructor = clazz.declaredConstructors
            .filter { it.parameterTypes.none { p -> p == DefaultConstructorMarker::class.java } }
            .firstOrNull() ?: throw RequestBindingException("${clazz.simpleName} 没有可绑定的构造器")
        constructor.isAccessible = true
        val args = constructor.parameterAnnotations.mapIndexed { index, annotations ->
            val field = annotations.filterIsInstance<RequestField>().firstOrNull()
                ?: throw RequestBindingException("参数 ${constructor.parameterTypes[index].simpleName} 缺少 @RequestField 注解")
            val value = values[field.value]
            if (field.required && value == null) {
                throw RequestBindingException("缺少必填字段 ${field.value}")
            }
            convert(value, constructor.parameterTypes[index], field.value)
        }
        @Suppress("UNCHECKED_CAST")
        return constructor.newInstance(*args.toTypedArray()) as T
    }

    private fun parseValues(body: String, contentType: String): Map<String, Any?> =
        if (contentType.contains("application/x-www-form-urlencoded")) {
            parseForm(body)
        } else {
            parseJson(body)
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

    private fun parseForm(body: String): Map<String, Any?> =
        body.split("&").mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq < 0) return@mapNotNull null
            val key = URLDecoder.decode(part.substring(0, eq), Charsets.UTF_8)
            val value = URLDecoder.decode(part.substring(eq + 1), Charsets.UTF_8)
            key to value
        }.toMap()

    /** 按 DTO 参数类型转换值 */
    private fun convert(value: Any?, type: Class<*>, fieldName: String): Any? {
        if (value == null) return null
        if (type.isInstance(value)) return value
        return when {
            type == String::class.java -> value.toString()
            type == Int::class.java || type == java.lang.Integer::class.java ->
                parseNumber(value.toString(), fieldName) { it.toInt() }
            type == Long::class.java || type == java.lang.Long::class.java ->
                parseNumber(value.toString(), fieldName) { it.toLong() }
            type == Boolean::class.java || type == java.lang.Boolean::class.java ->
                parseBoolean(value.toString(), fieldName)
            else -> throw RequestBindingException("字段 $fieldName 类型不匹配")
        }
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
