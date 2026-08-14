package org.example.web.annotation

/**
 * 标注 controller 方法入参：从 URL query string 绑定单个简单类型参数。
 * required = true 时缺失会导致绑定失败（400）。
 * 用法：fun list(@RequestParam("page", required = false) page: Int?): Response
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestParam(
    val value: String,
    val required: Boolean = false,
)
