package org.example.container.annotation

/**
 * 表现层组件标记注解。
 *
 * 语义：标注在控制器/接口入口类上，标识该类的表现层（Web/API/CLI）职责。
 * 被标注的类由 `AppContext` 扫描装配，构造器依赖（通常是 Service 层组件）由容器自动注入。
 *
 * 使用场景：
 * - HTTP 接口控制器、REST 端点、命令行入口、消息监听器等表现层类。
 *
 * 典型用法：
 * ```
 * @Controller
 * class MessageController(private val messageService: MessageService) {
 *     fun send(message: Message): String = messageService.send(message)
 * }
 *
 * val controller = AppContext().scan("com.example").get(MessageController::class.java)
 * ```
 *
 * 注意事项：
 * - 与 @Service/@Repository/@Component 一样，仅作标记，容器并不区分注解做不同处理；
 * - 仅允许标注在类上，必须为 RUNTIME 保留策略。
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Controller
