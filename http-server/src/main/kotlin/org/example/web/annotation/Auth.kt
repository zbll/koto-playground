package org.example.web.annotation

/**
 * 标注 controller 方法（或类）要求请求已认证（携带有效登录凭证）。
 *
 * 职责：声明式鉴权标记——框架在路由分发前检查标注 [Auth] 的端点，
 * 若请求未通过认证（[org.example.web.RequestContext] 中不存在 [AUTH_USER_ATTRIBUTE] 标记），
 * 抛出 [org.example.web.UnauthorizedException]，由 [org.example.web.ErrorHandler.unauthorized]
 * 生成响应（默认 401，可在 main 中通过 WebServer.errorHandler 覆盖）。
 *
 * 使用场景：REST 资源需要登录后才能访问的端点；类级标注等价于标注类内全部方法，
 * 方法级标注仅作用于单个方法。
 *
 * 使用示例：
 * ```
 * @Controller
 * class UserController {
 *     @Auth
 *     @GetMapping("/me")
 *     fun me(): Response
 * }
 * ```
 *
 * 注意：
 * - 认证标记本身由鉴权拦截器（如 app 层的 AuthInterceptor）在解析 token 后写入 RequestContext；
 * - 未注册鉴权拦截器时，所有 [Auth] 端点都会视为未认证；
 * - 标记值即当前登录主体的标识（如 userId），controller/service 可据此读取当前用户。
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Auth

/**
 * 认证标记写入 [org.example.web.RequestContext] 的键。
 *
 * 鉴权拦截器校验通过后调用 `RequestContext.setAttribute(AUTH_USER_ATTRIBUTE, userId)`；
 * 框架以此判定请求是否已认证，controller/service 读取同一键获取当前登录主体标识。
 */
const val AUTH_USER_ATTRIBUTE = "auth.user"
