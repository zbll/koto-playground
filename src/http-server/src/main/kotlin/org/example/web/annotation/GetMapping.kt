package org.example.web.annotation

/**
 * 绑定 GET 请求到方法的路由注解。
 *
 * 标注在 controller 方法上，将该方法注册为处理指定路径的 GET 请求；
 * 若类上同时标有 [RequestMapping]，实际路由路径为类前缀 + 本路径。
 *
 * 使用示例：
 * ```
 * @GetMapping("/messages")
 * fun list(@RequestParam("page") page: Int?): Response = ...
 * ```
 *
 * 注意：路由为精确匹配，不支持路径参数占位符。
 *
 * @param path 路由路径，以 / 开头（如 "/messages"）
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GetMapping(val path: String)
