package org.example.web

/**
 * 请求级上下文：以 ThreadLocal 存储当前请求的 attribute，供拦截器 / controller / service 共享。
 *
 * 职责：提供请求粒度的键值存取，生命周期由框架在 [org.example.web.router.RouterHandler]
 * 处理请求时统一管理（入口清空、出口 finally 清空），保证线程池线程复用时不残留旧状态。
 *
 * 为什么不用 HttpExchange attribute：JDK HttpServer 在同一 keep-alive 连接的前后请求间
 * 会复用 exchange 的 attribute map（跨请求泄漏），认证状态等敏感信息会污染下一个请求；
 * RequestContext 按线程隔离并由框架保证清理，不存在该问题。
 *
 * 使用场景：鉴权拦截器写入认证标记（如 [org.example.web.annotation.AUTH_USER_ATTRIBUTE]），
 * controller / service 在任意深度读取当前登录主体。
 *
 * 注意：
 * - 只在请求处理线程内有效，跨线程传递会读取到错误上下文；
 * - 框架保证请求结束后清理，使用方无需（也不应）自行清理；
 * - 测试中直接调用时需手动 [clear]，避免污染其他测试。
 */
object RequestContext {

    private val attributes = ThreadLocal.withInitial { mutableMapOf<String, Any?>() }

    /** 写入当前请求的 attribute；覆盖同名旧值 */
    fun setAttribute(name: String, value: Any?) {
        attributes.get()[name] = value
    }

    /** 读取当前请求的 attribute；不存在返回 null */
    fun getAttribute(name: String): Any? = attributes.get()[name]

    /** 清空当前线程的请求上下文并释放 ThreadLocal（由框架在请求结束时调用） */
    fun clear() {
        attributes.remove()
    }
}
