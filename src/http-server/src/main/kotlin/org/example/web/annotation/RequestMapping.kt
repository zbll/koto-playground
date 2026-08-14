package org.example.web.annotation

/**
 * 类级路由前缀：标注在 Controller 类上，类内方法的路由自动拼接此前缀。
 * 约定：前缀以 / 开头且不以 / 结尾（如 "/api"），方法路径以 / 开头。
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestMapping(val path: String)
