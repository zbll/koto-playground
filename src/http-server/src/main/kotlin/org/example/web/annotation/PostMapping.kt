package org.example.web.annotation

/** 绑定 POST 请求到方法的路由注解 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class PostMapping(val path: String)
