package org.example.web

import com.sun.net.httpserver.HttpExchange
import com.utils.LogConfig
import com.utils.LogRecord
import com.utils.LogTarget
import com.utils.LoggerFactory
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
import org.example.web.interceptor.RequestLogInterceptor
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 收集型输出目标：避免测试向控制台和日志文件写入 */
private class CollectTarget : LogTarget {
    val lines = mutableListOf<String>()
    override fun write(record: LogRecord, formatted: String) {
        lines += formatted
    }
}

private class PingController {

    @GetMapping("/ping")
    fun ping(exchange: HttpExchange?): Response =
        Response(200, "pong", "text/plain; charset=utf-8")
}

private class EchoController {

    @PostMapping("/echo")
    fun echo(exchange: HttpExchange?): Response {
        val body = exchange!!.requestBody.readBytes().toString(Charsets.UTF_8)
        return Response(200, """{"received":"$body"}""", "text/plain; charset=utf-8")
    }
}

class WebServerTest {

    @Test
    fun `start 绑定端口后可通过 HTTP 访问`() {
        val target = CollectTarget()
        LoggerFactory.configure(LogConfig(targets = listOf(target)))
        val server = WebServer(0).register(PingController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/ping")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            assertEquals("pong", connection.inputStream.bufferedReader().readText())
        } finally {
            server.stop()
            LoggerFactory.configure(LogConfig()) // 恢复默认配置，避免影响其他测试
        }
    }

    @Test
    fun `日志记录 query 和响应体`() {
        val target = CollectTarget()
        LoggerFactory.configure(LogConfig(targets = listOf(target)))
        val server = WebServer(0)
            .addInterceptor(RequestLogInterceptor(LoggerFactory.getLogger("test")))
            .register(PingController())
            .start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/ping?name=zbl")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            connection.inputStream.use { it.readBytes() }

            val line = target.lines.single { it.contains("GET /ping -> 200") }
            assertTrue(line.contains("query=name=zbl"), "实际日志: $line")
            assertTrue(line.contains("responseBody=pong"), "实际日志: $line")
        } finally {
            server.stop()
            LoggerFactory.configure(LogConfig())
        }
    }

    @Test
    fun `日志记录请求体且 controller 能读到完整入参`() {
        val target = CollectTarget()
        LoggerFactory.configure(LogConfig(targets = listOf(target)))
        val server = WebServer(0)
            .addInterceptor(RequestLogInterceptor(LoggerFactory.getLogger("test")))
            .register(EchoController())
            .start()
        try {
            val payload = """{"message":"你好"}"""
            val connection = URI("http://localhost:${server.actualPort()}/echo")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"received":"{"message":"你好"}"}""",
                connection.inputStream.bufferedReader().readText(),
            )

            val line = target.lines.single { it.contains("POST /echo -> 200") }
            assertTrue(line.contains("""requestBody={"message":"你好"}"""), "实际日志: $line")
            assertTrue(line.contains("""responseBody={"received":"{"message":"你好"}"}"""), "实际日志: $line")
        } finally {
            server.stop()
            LoggerFactory.configure(LogConfig())
        }
    }
}
