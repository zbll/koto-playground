package org.example.controller

import com.sun.net.httpserver.HttpExchange
import org.example.container.annotation.Controller
import org.example.model.UserView
import org.example.service.UserService
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.annotation.GetMapping
import org.example.web.annotation.RequestMapping

/**
 * 用户信息接口。/me 受鉴权保护，userId 由 AuthInterceptor 校验后写入 attribute。
 */
@Controller
@RequestMapping("/api")
class UserController(private val userService: UserService) {

    @GetMapping("/me")
    fun me(exchange: HttpExchange?): Response {
        val userId = exchange?.getAttribute("userId") as? Long
            ?: return ApiResult.error(401, "未登录").toResponse()
        val user = userService.findById(userId)
            ?: return ApiResult.error(401, "用户不存在").toResponse()
        return ApiResult.ok(UserView(user.id, user.username)).toResponse()
    }
}
