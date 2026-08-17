package org.example.web

import com.sun.net.httpserver.HttpExchange
import org.example.logger.LogConfig
import org.example.logger.LogRecord
import org.example.logger.LogTarget
import org.example.logger.LoggerFactory
import org.example.web.annotation.GetMapping
import org.example.web.interceptor.Interceptor
import org.example.web.interceptor.RequestLogInterceptor
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** 收集型输出目标：避免测试向控制台和日志文件写入 */
private class RecordingTarget : LogTarget {
    val lines = mutableListOf<String>()
    override fun write(record: LogRecord, formatted: String) {
        lines += formatted
    }
}

/** 统计被调用次数的 controller，用于验证短路时 controller 不执行 */
private class CountingController {
    var pingCount = 0

    @GetMapping("/ping")
    fun ping(): Response {
        pingCount++
        return Response(200, "pong", "text/plain; charset=utf-8")
    }
}

/** 返回含 token JSON 的 controller，用于验证请求日志脱敏 */
private class TokenController {

    @GetMapping("/token")
    fun token(): Response = Response(200, """{"accessToken":"secret123","refreshToken":"secret456"}""")
}

class InterceptorTest {

    /** 发起 GET 请求，返回 (状态码, 响应体) */
    private fun get(
        server: WebServer,
        path: String,
        headers: Map<String, String> = emptyMap(),
    ): Pair<Int, String> {
        val connection = URI("http://localhost:${server.actualPort()}$path")
            .toURL()
            .openConnection() as HttpURLConnection
        headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.readText() ?: ""
        return status to body
    }

    /** 启动带拦截器的服务，跑完自动停止并恢复默认日志配置；controller 须命名传参 */
    private fun <T> withServer(
        vararg interceptors: Interceptor,
        controller: Any = CountingController(),
        withLog: Boolean = false,
        block: (WebServer, RecordingTarget) -> T,
    ): T {
        val target = RecordingTarget()
        LoggerFactory.configure(LogConfig(targets = listOf(target)))
        val server = WebServer(0)
        if (withLog) {
            // 日志拦截器须在 configure 之后构造，才能写入收集型 target
            server.addInterceptor(RequestLogInterceptor(LoggerFactory.getLogger("test")))
        }
        interceptors.forEach { server.addInterceptor(it) }
        server.register(controller).start()
        try {
            return block(server, target)
        } finally {
            server.stop()
            LoggerFactory.configure(LogConfig())
        }
    }

    @Test
    fun `beforeRequest 返回 null 放行 afterRequest 可修改响应`() {
        withServer(
            object : Interceptor {
                override fun afterRequest(exchange: HttpExchange, response: Response): Response =
                    response.copy(body = response.body + "|after")
            },
        ) { server, _ ->
            val (status, body) = get(server, "/ping")
            assertEquals(200, status)
            assertEquals("pong|after", body)
        }
    }

    @Test
    fun `beforeRequest 返回非 null 短路 后续 before 和 controller 不执行但响应走 after 链`() {
        val controller = CountingController()
        var afterCalled = false
        withServer(
            object : Interceptor {
                override fun beforeRequest(exchange: HttpExchange): Response? =
                    Response(401, "denied", "text/plain; charset=utf-8")
            },
            object : Interceptor {
                override fun beforeRequest(exchange: HttpExchange): Response? {
                    fail("短路后不应再执行后续拦截器的 beforeRequest")
                    return null
                }

                override fun afterRequest(exchange: HttpExchange, response: Response): Response {
                    afterCalled = true
                    return response
                }
            },
            controller = controller,
        ) { server, _ ->
            val (status, body) = get(server, "/ping")
            assertEquals(401, status)
            assertEquals("denied", body)
            assertEquals(0, controller.pingCount, "短路后 controller 不应执行")
            assertTrue(afterCalled, "短路响应也应经过 after 链")
        }
    }

    @Test
    fun `短路响应也会写入请求日志`() {
        withServer(
            object : Interceptor {
                override fun beforeRequest(exchange: HttpExchange): Response? =
                    Response(403, "forbidden", "text/plain; charset=utf-8")
            },
            withLog = true,
        ) { server, target ->
            get(server, "/ping?x=1")
            val line = target.lines.single { it.contains("GET /ping -> 403") }
            assertTrue(line.contains("responseBody=forbidden"), "实际日志: $line")
        }
    }

    @Test
    fun `多个 afterRequest 按注册顺序链式传递`() {
        withServer(
            object : Interceptor {
                override fun afterRequest(exchange: HttpExchange, response: Response): Response =
                    response.copy(body = response.body + "|a")
            },
            object : Interceptor {
                override fun afterRequest(exchange: HttpExchange, response: Response): Response =
                    response.copy(body = response.body + "|b")
            },
        ) { server, _ ->
            val (_, body) = get(server, "/ping")
            assertEquals("pong|a|b", body)
        }
    }

    @Test
    fun `拦截器抛异常返回 500`() {
        withServer(
            object : Interceptor {
                override fun beforeRequest(exchange: HttpExchange): Response? =
                    throw IllegalStateException("boom")
            },
        ) { server, _ ->
            val (status, body) = get(server, "/ping")
            assertEquals(500, status)
            assertTrue(body.contains("interceptor error"), "实际响应体: $body")
        }
    }

    @Test
    fun `afterRequest 抛异常中断剩余拦截器并返回 500`() {
        var secondAfterCalled = false
        withServer(
            object : Interceptor {
                override fun afterRequest(exchange: HttpExchange, response: Response): Response =
                    throw IllegalStateException("boom")
            },
            object : Interceptor {
                override fun afterRequest(exchange: HttpExchange, response: Response): Response {
                    secondAfterCalled = true
                    return response
                }
            },
        ) { server, _ ->
            val (status, body) = get(server, "/ping")
            assertEquals(500, status)
            assertTrue(body.contains("interceptor error"), "实际响应体: $body")
            assertFalse(secondAfterCalled, "after 抛异常后不应再执行后续拦截器")
        }
    }

    @Test
    fun `鉴权拦截器 无 token 401 带 token 放行`() {
        withServer(
            object : Interceptor {
                override fun beforeRequest(exchange: HttpExchange): Response? {
                    val token = exchange.requestHeaders.getFirst("Authorization")
                    return if (token == null) Response(401, """{"error":"unauthorized"}""") else null
                }
            },
        ) { server, _ ->
            val (status, body) = get(server, "/ping")
            assertEquals(401, status)
            assertTrue(body.contains("unauthorized"), "实际响应体: $body")

            val (okStatus, okBody) = get(server, "/ping", mapOf("Authorization" to "Bearer demo"))
            assertEquals(200, okStatus)
            assertEquals("pong", okBody)
        }
    }

    @Test
    fun `请求日志中 accessToken 与 refreshToken 被脱敏`() {
        withServer(controller = TokenController(), withLog = true) { server, target ->
            get(server, "/token")

            val line = target.lines.single { it.contains("GET /token -> 200") }
            assertTrue(line.contains(""""accessToken":"***""""), "实际日志: $line")
            assertTrue(line.contains(""""refreshToken":"***""""), "实际日志: $line")
            assertTrue(!line.contains("secret123"), "accessToken 不应泄露: $line")
            assertTrue(!line.contains("secret456"), "refreshToken 不应泄露: $line")
        }
    }
}
