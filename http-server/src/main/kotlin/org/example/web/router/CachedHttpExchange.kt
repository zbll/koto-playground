package org.example.web.router

import com.sun.net.httpserver.Headers
import com.sun.net.httpserver.HttpContext
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpPrincipal
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.URI

/**
 * 缓存请求体的 HttpExchange 包装。
 *
 * 职责：框架先读走请求体用于日志等横切处理，controller 仍能通过 [getRequestBody] 读到完整内容。
 * 除请求体外，其余行为全部委托给原始 exchange。
 *
 * 使用场景：由 RouterHandler 在分发前构造，作为拦截器与 controller 收到的 exchange 实例，
 * 从而在写日志读取请求体后仍保证 controller 读到完整入参。
 *
 * 注意：
 * - [getRequestBody] 每次返回新流：多个读取方（日志拦截器、controller）互不干扰，都可读到完整 body；
 * - 委托方法不重复校验状态，行为与底层 [HttpExchange] 一致。
 *
 * @param delegate 被包装的原始 HttpExchange
 * @param requestBodyBytes 缓存下来的完整请求体字节
 */
class CachedHttpExchange(
    private val delegate: HttpExchange,
    private val requestBodyBytes: ByteArray,
) : HttpExchange() {

    /** 请求头：委托给原始 exchange */
    override fun getRequestHeaders(): Headers = delegate.requestHeaders
    /** 响应头：委托给原始 exchange */
    override fun getResponseHeaders(): Headers = delegate.responseHeaders
    /** 请求 URI：委托给原始 exchange */
    override fun getRequestURI(): URI = delegate.requestURI
    /** 请求方法：委托给原始 exchange */
    override fun getRequestMethod(): String = delegate.requestMethod
    /** HTTP 上下文：委托给原始 exchange */
    override fun getHttpContext(): HttpContext = delegate.httpContext
    /** 关闭连接：委托给原始 exchange */
    override fun close() = delegate.close()

    /**
     * 返回缓存请求体的只读流。
     *
     * 每次调用都返回新流，多个读取方可各自完整读取，互不影响。
     *
     * @return 指向缓存请求体字节的新输入流
     */
    override fun getRequestBody(): InputStream = ByteArrayInputStream(requestBodyBytes)
    /** 响应体：委托给原始 exchange */
    override fun getResponseBody(): OutputStream = delegate.responseBody

    /**
     * 发送响应头：委托给原始 exchange。
     *
     * @param rCode HTTP 状态码
     * @param responseLength 响应体长度，约定见 HttpExchange.sendResponseHeaders
     */
    override fun sendResponseHeaders(rCode: Int, responseLength: Long) =
        delegate.sendResponseHeaders(rCode, responseLength)

    /** 远端地址：委托给原始 exchange */
    override fun getRemoteAddress(): InetSocketAddress = delegate.remoteAddress
    /** 响应状态码：委托给原始 exchange */
    override fun getResponseCode(): Int = delegate.responseCode
    /** 本地地址：委托给原始 exchange */
    override fun getLocalAddress(): InetSocketAddress = delegate.localAddress
    /** 协议：委托给原始 exchange */
    override fun getProtocol(): String = delegate.protocol
    /** 认证主体：委托给原始 exchange */
    override fun getPrincipal(): HttpPrincipal = delegate.principal
    /** 读 attribute：委托给原始 exchange */
    override fun getAttribute(name: String): Any? = delegate.getAttribute(name)
    /** 写 attribute：委托给原始 exchange */
    override fun setAttribute(name: String, value: Any) = delegate.setAttribute(name, value)
    /** 替换请求/响应流：委托给原始 exchange */
    override fun setStreams(i: InputStream?, o: OutputStream?) = delegate.setStreams(i, o)
}
