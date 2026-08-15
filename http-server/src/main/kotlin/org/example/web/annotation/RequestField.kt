package org.example.web.annotation

/**
 * 标注 DTO 成员，指定它对应的请求字段名（JSON 字段名或 form-urlencoded 字段名）。
 *
 * 职责：把 DTO 构造器参数与请求体字段建立映射，驱动 [org.example.web.binder.RequestBinder] 绑定。
 * 支持标注在构造器参数上或 DTO 属性字段上。
 *
 * 使用场景：定义请求 DTO 时使用；required = true 时该字段必填，缺失会导致绑定失败（400）。
 *
 * 使用示例：
 * ```
 * data class Req(@RequestField("message", required = true) val text: String?)
 * ```
 *
 * 注意：绑定失败（缺必填、类型不匹配等）统一抛 [org.example.web.binder.RequestBindingException]，框架转为 400。
 *
 * @param value 请求字段名（JSON 键名 / form 字段名）
 * @param required 是否必填，默认 false；为 true 且请求中缺失该字段时绑定失败
 */
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestField(
    val value: String,
    val required: Boolean = false,
)
