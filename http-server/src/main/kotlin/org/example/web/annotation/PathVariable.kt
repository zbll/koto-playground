package org.example.web.annotation

/**
 * 标注 controller 方法入参：从 URL 路径模板占位符绑定单个简单类型参数。
 *
 * 职责：声明方法的一个参数取自路径模板中的 `{name}` 占位符（如 `/user/{id}`），
 * 绑定过程由 [org.example.web.router.Router] 在路由匹配时完成。
 *
 * 使用场景：REST 风格资源定位，如 `GET /user/{id}`；与 [RequestBody]、[RequestParam] 互斥，
 * 不可同时标注在同一参数上。
 *
 * 使用示例：
 * ```
 * @GetMapping("/user/{id}")
 * fun getUser(@PathVariable("id") id: Long): Response
 * ```
 *
 * 注意：
 * - 参数类型必须是简单类型（String / Int / Long / Boolean 及包装类）；
 * - 占位符名必须与路由路径模板中的 `{name}` 一致，且路径段不能为空；
 * - 路径参数天然必填：未匹配到对应占位符的请求不会命中该路由。
 *
 * @param value 路径模板中的占位符名
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class PathVariable(
    val value: String,
)
