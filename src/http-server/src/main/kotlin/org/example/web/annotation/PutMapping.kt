package org.example.web.annotation

/** 绑定 PUT 请求到方法的路由注解 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class PutMapping(val path: String)
