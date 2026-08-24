package org.example.web

import com.sun.net.httpserver.HttpExchange
import org.example.logger.LogConfig
import org.example.logger.LogRecord
import org.example.logger.LogTarget
import org.example.logger.LoggerFactory
import org.example.web.RequestContext
import org.example.web.annotation.AUTH_USER_ATTRIBUTE
import org.example.web.annotation.Auth
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
import org.example.web.annotation.RequestBody
import org.example.web.annotation.RequestField
import org.example.web.annotation.RequestParam
import org.example.web.binder.UploadedFile
import org.example.web.interceptor.Interceptor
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

/** @RequestBody 显式标注来源：从请求体绑定 DTO */
private data class BodyRequest(
    @RequestField("message", required = true) val message: String?,
)

private class BodyController {

    @PostMapping("/body")
    fun body(@RequestBody request: BodyRequest): Response =
        Response(200, """{"message":"${request.message}"}""")
}

/** @RequestParam 显式标注来源：从 query 绑定简单类型 */
private class QueryController {

    @GetMapping("/query")
    fun query(@RequestParam("name", required = true) name: String): Response =
        Response(200, """{"name":"$name"}""")

    @GetMapping("/page")
    fun page(@RequestParam("page", required = false) page: Int?): Response =
        Response(200, """{"page":${page ?: 0}}""")
}

/** multipart 文件上传：文件 part 绑定为 UploadedFile */
private data class UploadRequest(
    @RequestField("desc") val desc: String?,
    @RequestField("file") val file: UploadedFile?,
)

private class UploadController {

    @PostMapping("/upload")
    fun upload(request: UploadRequest): Response {
        val file = request.file
        return Response(
            200,
            """{"desc":"${request.desc}","file":"${file?.filename}/${file?.bytes?.toString(Charsets.UTF_8)}"}""",
        )
    }
}

/** 二进制文件上传：返回字节 hex 校验无损 */
private class BinaryUploadController {

    @PostMapping("/upload-bin")
    fun upload(request: UploadRequest): Response {
        val bytes = request.file?.bytes ?: return Response(400, """{"error":"no file"}""")
        val hex = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return Response(200, """{"hex":"$hex","size":${bytes.size}}""")
    }
}

/** 模拟鉴权拦截器：向 RequestContext 写入认证标记，模拟 AuthInterceptor 行为 */
private class FakeAuthInterceptor(private val userId: Long? = 42L) : Interceptor {
    override fun beforeRequest(exchange: HttpExchange): Response? {
        if (userId != null) RequestContext.setAttribute(AUTH_USER_ATTRIBUTE, userId)
        return null
    }
}

/** @Auth 标注的受保护端点 */
@Auth
private class AuthApiController {

    @GetMapping("/auth-me")
    fun me(): Response = Response(200, "authed")
}

/** 小上限配置：便于测试读取硬上限 / 非文件部分 / 单文件 各自的上限 */
private val smallConfig = ServerConfig(
    port = 0,
    maxLogBodyLength = 500,
    threads = 4,
    maxRequestBytes = 1024,
    maxBodyBytes = 512,
    maxFileSize = 256,
)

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
    fun `请求体超过读取硬上限返回 413`() {
        val server = WebServer(0, config = smallConfig).register(EchoController()).start()
        try {
            val payload = "x".repeat(smallConfig.maxRequestBytes + 1)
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
    fun `文件超过单文件上限返回 413`() {
        val server = WebServer(0, config = smallConfig).register(UploadController()).start()
        try {
            val boundary = "testBoundary"
            val body = buildString {
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"file\"; filename=\"big.bin\"\r\n")
                append("Content-Type: application/octet-stream\r\n\r\n")
                append("x".repeat(smallConfig.maxFileSize + 1))
                append("\r\n--$boundary--\r\n")
            }
            val connection = URI("http://localhost:${server.actualPort()}/upload")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            assertEquals(413, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `请求体非文件部分超过上限返回 413`() {
        val server = WebServer(0, config = smallConfig).register(DtoController()).start()
        try {
            val payload = """{"message":"${"x".repeat(smallConfig.maxBodyBytes)}"}"""
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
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
    fun `@Auth 路由无认证标记返回 401`() {
        val server = WebServer(0).register(AuthApiController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/auth-me")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(401, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `@Auth 路由带认证标记返回 200`() {
        val server = WebServer(0)
            .addInterceptor(FakeAuthInterceptor(42L))
            .register(AuthApiController())
            .start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/auth-me")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, connection.responseCode)
            assertEquals("authed", connection.inputStream.bufferedReader().readText())
        } finally {
            server.stop()
        }
    }

    @Test
    fun `自定义 errorHandler 覆盖 @Auth 未认证响应`() {
        val custom = object : ErrorHandler {
            override fun unauthorized(exchange: HttpExchange?): Response =
                Response(401, """{"error":"请先登录"}""")
        }
        val server = WebServer(0).errorHandler(custom).register(AuthApiController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/auth-me")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(401, connection.responseCode)
            assertEquals(
                """{"error":"请先登录"}""",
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

    @Test
    fun `@RequestBody 参数从请求体绑定 DTO`() {
        val server = WebServer(0).register(BodyController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/body")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("""{"message":"你好"}""".toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"message":"你好"}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `@RequestBody 缺必填字段返回 400`() {
        val server = WebServer(0).register(BodyController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/body")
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
    fun `@RequestParam 参数从 query 绑定`() {
        val server = WebServer(0).register(QueryController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/query?name=zbl")
                .toURL()
                .openConnection() as HttpURLConnection

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"name":"zbl"}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `缺少必填 @RequestParam 返回 400`() {
        val server = WebServer(0).register(QueryController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/query")
                .toURL()
                .openConnection() as HttpURLConnection

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `可选 @RequestParam 缺省时为 null`() {
        val server = WebServer(0).register(QueryController()).start()
        try {
            val noParam = URI("http://localhost:${server.actualPort()}/page")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, noParam.responseCode)
            assertEquals("""{"page":0}""", noParam.inputStream.bufferedReader().readText())

            val withParam = URI("http://localhost:${server.actualPort()}/page?page=3")
                .toURL()
                .openConnection() as HttpURLConnection
            assertEquals(200, withParam.responseCode)
            assertEquals("""{"page":3}""", withParam.inputStream.bufferedReader().readText())
        } finally {
            server.stop()
        }
    }

    @Test
    fun `@RequestParam 类型错误返回 400`() {
        val server = WebServer(0).register(QueryController()).start()
        try {
            val connection = URI("http://localhost:${server.actualPort()}/page?page=abc")
                .toURL()
                .openConnection() as HttpURLConnection

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `multipart form-data 字段绑定到 DTO`() {
        val server = WebServer(0).register(DtoController()).start()
        try {
            val boundary = "testBoundary"
            val body = multipartBody(boundary, "message" to "你好", "count" to "3")
            val connection = URI("http://localhost:${server.actualPort()}/dto")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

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
    fun `multipart 缺必填字段返回 400`() {
        val server = WebServer(0).register(RequiredController()).start()
        try {
            val boundary = "testBoundary"
            val body = multipartBody(boundary, "other" to "x")
            val connection = URI("http://localhost:${server.actualPort()}/required")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            assertEquals(400, connection.responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `multipart 上传文本文件绑定文件名与内容`() {
        val server = WebServer(0).register(UploadController()).start()
        try {
            val boundary = "testBoundary"
            val body = buildString {
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"desc\"\r\n\r\n")
                append("说明\r\n")
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n")
                append("Content-Type: text/plain\r\n\r\n")
                append("hello 文件\r\n")
                append("--$boundary--\r\n")
            }
            val connection = URI("http://localhost:${server.actualPort()}/upload")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"desc":"说明","file":"a.txt/hello 文件"}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    @Test
    fun `multipart 上传二进制文件字节无损`() {
        val server = WebServer(0).register(BinaryUploadController()).start()
        try {
            val boundary = "testBoundary"
            val fileBytes = byteArrayOf(0x00, 0x01, 0xFE.toByte(), 0xFF.toByte())
            val prefix = "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"b.bin\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n"
            val suffix = "\r\n--$boundary--\r\n"
            val body = prefix.toByteArray(Charsets.ISO_8859_1) + fileBytes + suffix.toByteArray(Charsets.ISO_8859_1)

            val connection = URI("http://localhost:${server.actualPort()}/upload-bin")
                .toURL()
                .openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body) }

            assertEquals(200, connection.responseCode)
            assertEquals(
                """{"hex":"0001feff","size":4}""",
                connection.inputStream.bufferedReader().readText(),
            )
        } finally {
            server.stop()
        }
    }

    /** 构造 multipart/form-data 请求体：若干普通字段 */
    private fun multipartBody(boundary: String, vararg fields: Pair<String, String>): String =
        buildString {
            fields.forEach { (name, value) ->
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                append(value)
                append("\r\n")
            }
            append("--$boundary--\r\n")
        }
}
