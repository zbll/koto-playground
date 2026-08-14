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
 * 请求体绑定器：按 Content-Type 解析请求体（JSON / form-urlencoded）为字段 Map，
 * 再按 DTO 构造器参数上的 @RequestField 注解绑定，支持嵌套对象与 List。
 */
object RequestBinder {

    private val objectMapper = ObjectMapper()

    fun <T : Any> bind(exchange: HttpExchange, clazz: Class<T>): T {
        val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
        val contentType = exchange.requestHeaders.getFirst("Content-Type") ?: ""
        return bindFromMap(parseValues(body, contentType), clazz)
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
