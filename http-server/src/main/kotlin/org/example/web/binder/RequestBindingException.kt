package org.example.web.binder

/**
 * 请求绑定失败异常：Router 捕获后转 400。
 *
 * 触发场景：请求体不是合法 JSON、字段类型不匹配、缺少必填字段、
 * 参数缺少 [org.example.web.annotation.RequestField] 注解、DTO 结构不合规等。
 *
 * @param message 失败原因描述
 */
class RequestBindingException(message: String) : RuntimeException(message)
