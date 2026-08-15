package org.example.web.annotation

/**
 * 标注 controller 方法入参：从 URL query string 绑定单个简单类型参数。
 *
 * 职责：声明方法的一个参数取自 URL 查询串，绑定过程由 [org.example.web.binder.RequestBinder] 完成。
 *
 * 使用场景：GET 等请求的分页、筛选参数；与 [RequestBody] 互斥，不可同时标注在同一参数上。
 *
 * 使用示例：
 * ```
 * fun list(@RequestParam("page", required = false) page: Int?): Response
 * ```
 *
 * 注意：
 * - 参数类型必须是简单类型（String / Int / Long / Boolean 及包装类）；
 * - required = true 且查询串缺失时绑定失败（400）；required = false 时缺失绑定为 null。
 *
 * @param value 查询参数名
 * @param required 是否必填，默认 false；为 true 且请求中缺失该参数时绑定失败
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestParam(
    val value: String,
    val required: Boolean = false,
)
