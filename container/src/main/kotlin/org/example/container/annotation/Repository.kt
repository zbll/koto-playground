package org.example.container.annotation

/**
 * 数据访问层组件标记注解。
 *
 * 语义：标注在 DAO / Repository 实现类上，标识其数据访问职责，
 * 通常负责与数据库、缓存或外部存储交互。被标注的类由 `AppContext` 扫描装配。
 *
 * 使用场景：
 * - 基于 JDBC / ORM 的数据访问类、缓存访问类等。
 *
 * 典型用法：
 * ```
 * @Repository
 * class MessageRepository(private val database: DatabaseManager) {
 *     fun findAll(): List<Message> = database.query(...)
 * }
 *
 * val repo = AppContext().provide(database).scan("com.example").get(MessageRepository::class.java)
 * ```
 *
 * 注意事项：
 * - 仅作标记，容器按与 @Component 相同的方式装配，不区分注解类型；
 * - 仅允许标注在类上，必须为 RUNTIME 保留策略。
 */
@Component
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Repository
