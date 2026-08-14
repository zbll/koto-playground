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
 * 框架先读走请求体用于日志，controller 仍能通过 requestBody 读到完整内容。
 * 除 requestBody 外，其余行为全部委托给原始 exchange。
 * getRequestBody 每次返回新流：多个读取方（日志拦截器、controller）互不干扰，都可读到完整 body。
 */
class CachedHttpExchange(
    private val delegate: HttpExchange,
    private val requestBodyBytes: ByteArray,
) : HttpExchange() {

    override fun getRequestHeaders(): Headers = delegate.requestHeaders
    override fun getResponseHeaders(): Headers = delegate.responseHeaders
    override fun getRequestURI(): URI = delegate.requestURI
    override fun getRequestMethod(): String = delegate.requestMethod
    override fun getHttpContext(): HttpContext = delegate.httpContext
    override fun close() = delegate.close()
    override fun getRequestBody(): InputStream = ByteArrayInputStream(requestBodyBytes)
    override fun getResponseBody(): OutputStream = delegate.responseBody
    override fun sendResponseHeaders(rCode: Int, responseLength: Long) =
        delegate.sendResponseHeaders(rCode, responseLength)

    override fun getRemoteAddress(): InetSocketAddress = delegate.remoteAddress
    override fun getResponseCode(): Int = delegate.responseCode
    override fun getLocalAddress(): InetSocketAddress = delegate.localAddress
    override fun getProtocol(): String = delegate.protocol
    override fun getPrincipal(): HttpPrincipal = delegate.principal
    override fun getAttribute(name: String): Any? = delegate.getAttribute(name)
    override fun setAttribute(name: String, value: Any) = delegate.setAttribute(name, value)
    override fun setStreams(i: InputStream?, o: OutputStream?) = delegate.setStreams(i, o)
}
