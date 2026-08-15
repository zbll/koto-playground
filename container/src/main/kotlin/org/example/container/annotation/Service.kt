package org.example.container.annotation

/**
 * 业务层组件标记注解。
 *
 * 语义：标注在业务服务类上，标识其核心业务逻辑职责，
 * 通常封装领域规则与用例编排，并依赖 Repository 层组件。被标注的类由 `AppContext` 扫描装配。
 *
 * 使用场景：
 * - 业务用例/事务脚本类、领域服务类等。
 *
 * 典型用法：
 * ```
 * @Service
 * class MessageService(private val messageRepository: MessageRepository) {
 *     fun send(message: Message): String = messageRepository.save(message)
 * }
 *
 * val service = AppContext().scan("com.example").get(MessageService::class.java)
 * ```
 *
 * 注意事项：
 * - 仅作标记，容器按与 @Component 相同的方式装配，不区分注解类型；
 * - 仅允许标注在类上，必须为 RUNTIME 保留策略。
 */
@Component
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Service
