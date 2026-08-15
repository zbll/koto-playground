package org.example.web.annotation

import org.example.container.annotation.Component

/**
 * 表现层控制器标记注解（HTTP 控制器）。
 *
 * 语义：标注在控制器类上，标识其 Web 表现层职责；被标注的类由 `AppContext` 扫描装配，
 * 构造器依赖由容器自动注入，方法上的路由注解（@GetMapping 等）由 WebServer 反射注册。
 *
 * 本注解是 [Component] 的派生注解，容器通过元注解识别它纳入管理。
 */
@Component
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Controller
