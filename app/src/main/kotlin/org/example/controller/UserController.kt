package org.example.controller

import org.example.web.RequestContext
import org.example.web.annotation.Auth
import org.example.web.annotation.Controller
import org.example.model.UserView
import org.example.service.UserService
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.annotation.AUTH_USER_ATTRIBUTE
import org.example.web.annotation.GetMapping
import org.example.web.annotation.RequestMapping

/**
 * 用户信息接口。/me 标注 @Auth 受鉴权保护，userId 由框架校验认证标记后
 * 从 RequestContext 读取（AuthInterceptor 写入）。
 */
@Controller
@RequestMapping("/api")
class UserController(private val userService: UserService) {

    @Auth
    @GetMapping("/me")
    fun me(): Response {
        val userId = RequestContext.getAttribute(AUTH_USER_ATTRIBUTE) as? Long
            ?: return ApiResult.error(401, "未登录").toResponse()
        val user = userService.findById(userId)
            ?: return ApiResult.error(401, "用户不存在").toResponse()
        return ApiResult.ok(UserView(user.id, user.username)).toResponse()
    }
}
