package org.example.container.annotation

/** 通用组件标记：标注可被 AppContext 扫描装配的类 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Component
