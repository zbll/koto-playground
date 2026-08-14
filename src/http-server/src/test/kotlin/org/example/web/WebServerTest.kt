package org.example.web

import com.sun.net.httpserver.HttpExchange
import com.utils.LogConfig
import com.utils.LogRecord
import com.utils.LogTarget
import com.utils.LoggerFactory
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
import org.example.web.annotation.RequestField
import org.example.web.interceptor.RequestLogInterceptor
import org.example.web.router.RouterHandler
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

/** DTO 入参测试：@RequestField 注解映射请求字段 */
private data class DtoRequest(
    @RequestField("message") val text: String?,
    @RequestField("count") val count: Int?,
)

private class DtoController {

    @PostMapping("/dto")
    fun dto(request: DtoRequest): Response =
        Response(200, """{"text":"${request.text}","count":${request.count}}""")
}

/** 必填字段测试：@RequestField(required = true) 缺字段时绑定失败 */
private data class RequiredDto(
    @RequestField("name", required = true) val name: String?,
)

private class RequiredController {

    @PostMapping("/required")
    fun required(request: RequiredDto): Response = Response(200, """{"name":"${request.name}"}""")
}

/** 嵌套结构绑定测试：对象套对象 / 数组套对象 / 对象套数组 */
private data class UserDto(
    @RequestField("name") val name: String?,
    @RequestField("age") val age: Int?,
)

private data class TagDto(
    @RequestField("label", required = true) val label: String?,
)

private data class NestedRequest(
    @RequestField("user") val user: UserDto?,
    @RequestField("tags") val tags: List<TagDto>?,
    @RequestField("ids") val ids: List<Int>?,
)

private class NestedController {

    @PostMapping("/nested")
    fun nested(request: NestedRequest): Response {
        val user = request.user?.let { "${it.name}/${it.age}" } ?: "null"
        val tags = request.tags?.joinToString(",") { it.label ?: "-" } ?: "null"
        val ids = request.ids?.joinToString(",") ?: "null"
        return Response(200, """{"user":"$user","tags":"$tags","ids":"$ids"}""")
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

    @Test
    fun `POST 请求体超过上限返回 413`() {
        val server = WebServer(0).register(EchoController()).start()
        try {
            val payload = "x".repeat(RouterHandler.MAX_BODY_BYTES + 1)
            val connection = URI("http://localhost:${server.actualPort()}/echo")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            assertEquals(413, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `响应包含 nosniff 头`() {
        val server = WebServer(0).register(PingController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/ping")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            assertEquals("nosniff", connection.getHeaderField("X-Content-Type-Options"))
            connection.inputStream.use { it.readBytes() }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `DTO 参数从 JSON 绑定`() {
        val server = WebServer(0).register(DtoController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("""{"message":"你好","count":3}""".toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"text":"你好","count":3}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `DTO 参数从 form 绑定`() {
        val server = WebServer(0).register(DtoController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            connection.outputStream.use { it.write("message=你好&count=3".toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"text":"你好","count":3}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `非法 JSON 返回 400`() {
        val server = WebServer(0).register(DtoController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("{bad json".toByteArray(Charsets.UTF_8)) }

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `字段类型错误返回 400`() {
        val server = WebServer(0).register(DtoController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("""{"message":"hi","count":"abc"}""".toByteArray(Charsets.UTF_8)) }

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `自定义 errorHandler 生效于未匹配路径`() {
        val custom = object : ErrorHandler {
            override fun notFound(exchange: HttpExchange?): Response =
                Response(404, """{"error":"custom 404"}""")
        }
        val server = WebServer(0).errorHandler(custom).register(PingController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/nope")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(404, connection.responseCode)
            assertEquals(
                """{"error":"custom 404"}""",
                connection.errorStream?.bufferedReader()?.readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `缺必填字段返回 400`() {
        val server = WebServer(0).register(RequiredController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/required")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("""{"other":"x"}""".toByteArray(Charsets.UTF_8)) }

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `嵌套 DTO 对象套对象与数组绑定`() {
        val server = WebServer(0).register(NestedController()).start()
        try {
            val payload = """{"user":{"name":"张三","age":20},"tags":[{"label":"a"},{"label":"b"}],"ids":[1,2,3]}"""
            val connection = URI("http://localhost:${server.actualPort()}/nested")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"user":"张三/20","tags":"a,b","ids":"1,2,3"}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `嵌套数组元素缺必填字段返回 400`() {
        val server = WebServer(0).register(NestedController()).start()
        try {
            val payload = """{"user":{},"tags":[{"label":"ok"},{"other":"x"}],"ids":[]}"""
            val connection = URI("http://localhost:${server.actualPort()}/nested")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }
}
