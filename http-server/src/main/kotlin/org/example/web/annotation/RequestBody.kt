package org.example.web.annotation

/**
 * 标注 controller 方法入参：从请求体（JSON / form-urlencoded / multipart）绑定 DTO。
 *
 * 职责：声明该方法的一个参数从请求体绑定；绑定过程由 [org.example.web.binder.RequestBinder] 完成，
 * 支持嵌套对象与 List 字段。
 *
 * 使用场景：POST/PUT/PATCH 等方法接收请求体时使用，参数类型必须是带 [RequestField] 注解成员的 DTO；
 * 与 [RequestParam] 互斥，不可同时标注在同一参数上。
 *
 * 使用示例：
 * ```
 * fun create(@RequestBody request: CreateMessageRequest): Response
 * ```
 *
 * 注意：一个方法至多有一个请求体参数；绑定失败时框架返回 400。
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestBody
