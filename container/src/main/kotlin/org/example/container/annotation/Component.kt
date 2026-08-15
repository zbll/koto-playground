package org.example.container.annotation

/**
 * 通用组件标记注解。
 *
 * 语义：标注在类上，表示该类的实例可被 `AppContext` 扫描并纳入容器管理，
 * 由容器通过构造器注入自动装配，不要求类具备分层归属。
 *
 * 使用场景：
 * - 无明确分层定位的通用组件（工具类、基础设施类、适配器等）；
 * - 与 @Service/@Repository/@Controller 共同组成容器可识别的组件家族。
 *
 * 典型用法：
 * ```
 * @Component
 * class JsonMapper {
 *     fun toJson(obj: Any): String = ...
 * }
 *
 * val mapper = AppContext().scan("com.example").get(JsonMapper::class.java)
 * ```
 *
 * 注意事项：
 * - 仅允许标注在类上（@Target(AnnotationTarget.CLASS)），不支持方法与字段；
 * - 必须保持 RUNTIME 保留策略（@Retention(AnnotationRetention.RUNTIME)），
 *   容器依赖 Java 反射在运行时读取注解；
 * - 注解本身不携带任何属性，仅作为容器装配的标记。
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Component
