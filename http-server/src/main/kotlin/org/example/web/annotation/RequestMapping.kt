package org.example.web.annotation

/**
 * 类级路由前缀：标注在 Controller 类上，类内方法的路由自动拼接此前缀。
 *
 * 职责：统一组织一组接口的公共路径前缀，避免每个方法重复书写。
 *
 * 使用场景：给 controller 类标注本注解，类内所有方法路由的实际路径 = 前缀 + 方法路径。
 *
 * 使用示例：
 * ```
 * @RequestMapping("/api")
 * class MessageController {
 *     @GetMapping("/messages")
 *     fun list(): Response = ...
 * }
 * // 实际路由：GET /api/messages
 * ```
 *
 * 注意：约定前缀以 / 开头且不以 / 结尾（如 "/api"），方法路径以 / 开头。
 *
 * @param path 类级路径前缀，以 / 开头且不以 / 结尾
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestMapping(val path: String)
