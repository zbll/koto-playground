package org.example.controller

import org.example.container.annotation.Controller
import org.example.model.CreateMessageRequest
import org.example.service.MessageService
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
import org.example.web.annotation.RequestBody
import org.example.web.annotation.RequestMapping
import java.time.LocalDateTime

/**
 * 表现层：用注解绑定路由，处理 HTTP 请求、解析输入，调用 Service。
 * 方法签名约定：返回 Response；参数 0 个、1 个 HttpExchange，或 1 个 DTO（自动绑定）。
 */
@Controller
@RequestMapping("/api")
class MessageController(private val service: MessageService) {

    @GetMapping("/")
    fun welcome(): Response =
        ApiResult.ok("欢迎使用留言板服务。可用端点：GET /health、GET /messages、POST /messages(JSON {\"message\":\"...\"})").toResponse()

    @GetMapping("/health")
    fun health(): Response {
        val data = mapOf(
            "time" to LocalDateTime.now().toString(),
            "messages" to service.count(),
        )
        return ApiResult.ok(data).toResponse()
    }

    @GetMapping("/messages")
    fun list(): Response = ApiResult.ok(service.listMessages()).toResponse()

    @PostMapping("/messages")
    fun create(@RequestBody request: CreateMessageRequest): Response {
        val text = request.text
        if (text.isNullOrBlank()) {
            return ApiResult.error(400, "缺少 message 字段").toResponse()
        }
        return try {
            val message = service.addMessage(text)
            ApiResult.ok(message).toResponse(201)
        } catch (e: IllegalArgumentException) {
            ApiResult.error(400, e.message ?: "创建失败").toResponse()
        }
    }
}
