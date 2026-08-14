package org.example.web.annotation

/**
 * 标注 controller 方法入参：从请求体（JSON / form-urlencoded）绑定 DTO。
 * 用法：fun create(@RequestBody request: CreateMessageRequest): Response
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequestBody
