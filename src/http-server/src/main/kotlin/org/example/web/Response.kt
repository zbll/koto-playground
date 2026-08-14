package org.example.web

/**
 * HTTP 响应：状态码、响应体、内容类型。
 *
 * 职责：作为路由方法的标准返回值类型，由 [RouterHandler] 写出到客户端。
 *
 * 使用场景：controller 方法返回本对象，框架负责写状态码、Content-Type 头与响应体并关闭连接；
 * [ErrorHandler] 的实现也用它表达错误返回值。
 *
 * 使用示例：
 * ```
 * fun get(id: Int): Response = Response(200, """{"id":$id}""")
 * ```
 *
 * 注意：响应体为字符串，二进制内容需自行编码（如 Base64）；默认内容类型为
 * "application/json; charset=utf-8"，可按需覆盖。
 *
 * @param status HTTP 状态码（如 200、404、500）
 * @param body 响应体文本
 * @param contentType Content-Type 响应头值，默认 "application/json; charset=utf-8"
 */
data class Response(
    val status: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8",
)
