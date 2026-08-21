package org.example.web.binder

import com.sun.net.httpserver.HttpExchange
import org.example.web.annotation.RequestField
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import kotlin.jvm.internal.DefaultConstructorMarker

/**
 * 请求体绑定器：按 Content-Type 多态分派到对应 [BodyParser] 解析请求体为字段 Map，
 * 再按 DTO 构造器参数上的 [RequestField] 注解绑定，支持嵌套对象与 List。
 *
 * 职责：作为请求体 / query 参数到 Java/Kotlin 对象的转换枢纽，供 Router 在反射调用
 * controller 方法时绑定入参。
 *
 * 使用场景：框架内部使用；[configure] 需在并发处理请求前调用一次（WebServer.start 会调用），
 * 以设置请求体与文件大小上限。
 *
 * 注意：
 * - 基于反射读取 DTO 构造器与注解，未标注 [RequestField] 的构造器参数会绑定失败；
 * - 绑定失败统一抛 [RequestBindingException]，超限抛 [RequestBodyTooLargeException]；
 * - 本对象持有可变配置（maxBodyBytes），应在启动阶段配置完成后进入只读使用。
 */
object RequestBinder {

    private val formParser = FormBodyParser()
    private val multipartParser = MultipartBodyParser()
    private val jsonParser = JsonBodyParser()
    private val parsers: List<BodyParser> = listOf(formParser, multipartParser, jsonParser)

    /** 默认请求体（非文件部分）大小上限：5M */
    private const val DEFAULT_MAX_BODY_BYTES = 5 * 1024 * 1024

    /** 请求体（非文件部分）大小上限；WebServer 启动时按配置设置，未配置时用默认 */
    private var maxBodyBytes: Int = DEFAULT_MAX_BODY_BYTES

    /**
     * 配置请求体（非文件部分）与单个文件的大小上限。
     *
     * 应在并发处理请求前调用（框架在 WebServer.start 时调用）。
     *
     * @param maxBodyBytes 请求体非文件部分大小上限（字节）
     * @param maxFileSize 单个上传文件大小上限（字节）
     */
    fun configure(maxBodyBytes: Int, maxFileSize: Int) {
        this.maxBodyBytes = maxBodyBytes
        multipartParser.configure(maxFileSize)
    }

    /**
     * 读取请求体并按 Content-Type 分派解析，绑定为 [clazz] 类型的 DTO。
     *
     * 流程：读取完整请求体 → 按 Content-Type 选解析器（未匹配的由 JSON 兜底）→
     * 判定非文件部分是否超上限 → 按 [RequestField] 注解绑定到 DTO。
     *
     * @param exchange 当前 HTTP 交换对象，用于读取请求体与 Content-Type 头
     * @param clazz 目标 DTO 类型
     * @return 绑定完成的 DTO 实例
     * @throws RequestBindingException 请求体格式非法、缺必填字段、类型不匹配或 DTO 结构不合规时
     * @throws RequestBodyTooLargeException 非文件部分超过 maxBodyBytes 时
     */
    fun <T : Any> bind(exchange: HttpExchange, clazz: Class<T>): T {
        val bodyBytes = exchange.requestBody.readBytes()
        val contentType = exchange.requestHeaders.getFirst("Content-Type") ?: ""
        // 多态分派：按 Content-Type 选解析器，未匹配的由 JSON 兜底
        val parsed = parsers.first { it.supports(contentType) }.parse(bodyBytes, contentType)
        // 请求体大小判定剔除文件：非文件部分（总字节 - 文件字节）超过上限拒绝
        val nonFileBytes = bodyBytes.size - parsed.fileBytes
        if (nonFileBytes > maxBodyBytes) {
            throw RequestBodyTooLargeException("请求体超过大小上限 $maxBodyBytes 字节")
        }
        return bindFromMap(parsed.values, clazz)
    }

    /**
     * 从 URL query string 绑定单个简单类型参数；required 且缺失抛异常，否则返回 null。
     *
     * @param exchange 当前 HTTP 交换对象，用于读取 requestURI 的 rawQuery
     * @param name 查询参数名
     * @param required 是否必填；为 true 且缺失时抛异常
     * @param clazz 目标类型（String / Int / Long / Boolean 及包装类）
     * @return 绑定后的值；参数缺失且 required 为 false 时返回 null
     * @throws RequestBindingException 参数缺失且 required 为 true，或值无法转换为目标类型时
     */
    fun <T : Any> bindQuery(exchange: HttpExchange, name: String, required: Boolean, clazz: Class<T>): T? {
        val value = FormBodyParser.parseQuery(exchange.requestURI.rawQuery)[name]
        if (value == null) {
            if (required) throw RequestBindingException("缺少必填参数 $name")
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return convert(value, clazz, name) as T
    }

    /**
     * 从 URL 路径参数绑定单个简单类型参数。
     *
     * 路径参数由路由模板匹配时提取（如 `/user/{id}` 中的 id），此处只做类型转换。
     *
     * @param value 路径参数原始字符串
     * @param clazz 目标类型（String / Int / Long / Boolean 及包装类）
     * @param name 路径参数名，用于错误信息
     * @return 转换后的值
     * @throws RequestBindingException 值无法转换为目标类型时
     */
    fun <T : Any> bindPath(value: String, clazz: Class<T>, name: String): T {
        @Suppress("UNCHECKED_CAST")
        return convert(value, clazz, name) as T
    }

    /**
     * 从字段 Map 绑定到 DTO。
     *
     * 选取无 DefaultConstructorMarker 的构造器，按构造器参数上的 [RequestField] 注解
     * 逐参数取值并转换；嵌套 DTO 通过 [bindNested] 递归复用。
     *
     * @param values 解析出的字段 Map
     * @param clazz 目标 DTO 类型
     * @return 绑定完成的 DTO 实例
     * @throws RequestBindingException 无可用构造器、参数缺注解、缺必填字段或类型不匹配时
     */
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

    /** 按目标类型递归转换值：参数化类型走 [convertList]，类类型走 [convertClass]，其余原样返回 */
    private fun convert(value: Any?, type: Type, fieldName: String): Any? {
        if (value == null) return null
        return when (type) {
            is ParameterizedType -> convertList(value, type, fieldName)
            is Class<*> -> convertClass(value, type, fieldName)
            else -> value
        }
    }

    /**
     * 参数化类型转换：仅支持 List<T>，元素按泛型实参递归转换（支持数组套数组 / 数组套对象）。
     *
     * @param value 待转换的值，应为 List
     * @param type 目标参数化类型
     * @param fieldName 字段名，用于错误信息
     * @return 转换后的 List
     * @throws RequestBindingException 目标不是 List、值不是数组或缺少泛型元素类型时
     */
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

    /** 基本类型转换或嵌套 DTO 绑定；类型不匹配时抛异常 */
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

    /** 嵌套对象绑定：值必须是 Map，递归调用 [bindFromMap] */
    private fun bindNested(value: Any?, type: Class<*>, fieldName: String): Any {
        if (value !is Map<*, *>) {
            throw RequestBindingException("字段 $fieldName 应为对象")
        }
        @Suppress("UNCHECKED_CAST")
        return bindFromMap(value as Map<String, Any?>, type)
    }

    /** 判定是否为 DTO：存在构造器参数带 [RequestField] 注解 */
    private fun isDto(type: Class<*>): Boolean =
        type.declaredConstructors.any { ctor ->
            ctor.parameterTypes.none { it == DefaultConstructorMarker::class.java } &&
                ctor.parameterAnnotations.any { anns -> anns.any { it is RequestField } }
        }

    /** 数值字符串转换；解析失败抛字段不是合法数字 */
    private fun parseNumber(raw: String, fieldName: String, parse: (String) -> Any): Any =
        try {
            parse(raw)
        } catch (e: NumberFormatException) {
            throw RequestBindingException("字段 $fieldName 不是合法数字")
        }

    /** 布尔字符串转换；非 true/false 抛字段不是合法布尔值 */
    private fun parseBoolean(raw: String, fieldName: String): Boolean =
        when (raw.lowercase()) {
            "true" -> true
            "false" -> false
            else -> throw RequestBindingException("字段 $fieldName 不是合法布尔值")
        }
}
