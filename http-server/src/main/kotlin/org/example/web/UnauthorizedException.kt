package org.example.web

/**
 * 未认证异常：访问标注 [org.example.web.annotation.Auth] 的端点但请求未携带有效登录凭证。
 *
 * 职责：由框架在路由分发时抛出，转交 [ErrorHandler.unauthorized] 生成响应（默认 401）。
 * controller / service 业务代码也可主动抛出本异常，表示"当前用户无权执行该操作"。
 *
 * @param message 异常说明，默认「未登录」；自定义 ErrorHandler 可读取后拼入响应
 */
class UnauthorizedException(message: String = "未登录") : RuntimeException(message)
