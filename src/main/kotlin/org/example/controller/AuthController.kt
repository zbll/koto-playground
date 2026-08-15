package org.example.controller

import com.sun.net.httpserver.HttpExchange
import org.example.container.annotation.Controller
import org.example.interceptor.extractBearerToken
import org.example.model.LoginRequest
import org.example.model.RefreshRequest
import org.example.model.RegisterRequest
import org.example.service.TokenService
import org.example.service.UserService
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.annotation.PostMapping
import org.example.web.annotation.RequestBody
import org.example.web.annotation.RequestMapping

/**
 * 认证接口：注册、登录、刷新、注销。
 * 注册不自动登录；登录/刷新返回 token 对；注销吊销 refresh 并在必要时拉黑 access。
 */
@Controller
@RequestMapping("/api/auth")
class AuthController(
    private val userService: UserService,
    private val tokenService: TokenService,
) {

    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): Response {
        val username = request.username ?: return ApiResult.error(400, "用户名和密码不能为空").toResponse()
        val password = request.password ?: return ApiResult.error(400, "用户名和密码不能为空").toResponse()
        return try {
            userService.register(username, password)
            ApiResult.ok(message = "注册成功").toResponse(201)
        } catch (e: IllegalArgumentException) {
            ApiResult.error(400, e.message ?: "注册失败").toResponse()
        }
    }

    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): Response {
        val username = request.username ?: return ApiResult.error(400, "用户名和密码不能为空").toResponse()
        val password = request.password ?: return ApiResult.error(400, "用户名和密码不能为空").toResponse()
        return try {
            val user = userService.login(username, password)
            ApiResult.ok(tokenService.issue(user.id)).toResponse()
        } catch (e: IllegalArgumentException) {
            ApiResult.error(401, e.message ?: "登录失败").toResponse()
        }
    }

    @PostMapping("/refresh")
    fun refresh(@RequestBody request: RefreshRequest): Response {
        val refreshToken = request.refreshToken ?: return ApiResult.error(400, "缺少 refreshToken").toResponse()
        val pair = tokenService.refresh(refreshToken)
            ?: return ApiResult.error(401, "refresh token 无效或已过期").toResponse()
        return ApiResult.ok(pair).toResponse()
    }

    @PostMapping("/logout")
    fun logout(exchange: HttpExchange?, @RequestBody request: RefreshRequest): Response {
        val refreshToken = request.refreshToken ?: return ApiResult.error(400, "缺少 refreshToken").toResponse()
        tokenService.revoke(extractBearerToken(exchange), refreshToken)
        return ApiResult.ok(message = "已注销").toResponse()
    }
}
