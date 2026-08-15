package org.example.web

import com.fasterxml.jackson.databind.ObjectMapper

/**
 * 统一响应体：code + message + data，是所有 HTTP 接口返回 JSON 的统一结构。
 *
 * code = 0 表示成功，非 0 表示错误（与 HTTP 状态码对齐，如 400/401/404/413/500）。
 * 提供 [toJson] 转 JSON 字符串、[toResponse] 直接转框架 [Response]。
 *
 * @param code 业务码，0 成功，非 0 错误
 * @param message 提示信息
 * @param data 业务数据，可为任意可序列化对象；错误时为 null
 */
data class ApiResult(
    val code: Int,
    val message: String,
    val data: Any? = null,
) {
    /** 序列化为 JSON 字符串；data 为 null 时输出 `"data":null` */
    fun toJson(): String = mapper.writeValueAsString(this)

    /**
     * 转框架 [Response]：成功（code=0）默认 HTTP 200，错误用 code 作为 HTTP 状态码。
     *
     * @param httpStatus 可选，覆盖默认 HTTP 状态码（如创建资源时传 201）
     */
    fun toResponse(httpStatus: Int? = null): Response =
        Response(httpStatus ?: if (code == 0) 200 else code, toJson())

    companion object {
        private val mapper = ObjectMapper()

        /** 构造成功响应 */
        fun ok(data: Any? = null, message: String = "ok"): ApiResult = ApiResult(0, message, data)

        /** 构造失败响应 */
        fun error(code: Int, message: String): ApiResult = ApiResult(code, message, null)
    }
}
