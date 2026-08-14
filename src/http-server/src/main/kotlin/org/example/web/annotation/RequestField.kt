package org.example.web.annotation

/**
 * 标注 DTO 成员，指定它对应的请求字段名（JSON 字段名或 form-urlencoded 字段名）。
 * required = true 时该字段必填，缺失会导致绑定失败（400）。
 * 用法：data class Req(@RequestField("message", required = true) val text: String?)
 */
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestField(
    val value: String,
    val required: Boolean = false,
)
