package org.example.web

/** HTTP 响应：状态码、响应体、内容类型 */
data class Response(
    val status: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8",
)
