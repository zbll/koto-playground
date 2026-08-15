package org.example

import com.fasterxml.jackson.databind.ObjectMapper
import org.example.logger.LogConfig
import org.example.logger.LoggerFactory
import org.example.container.AppContext
import org.example.controller.AuthController
import org.example.controller.UserController
import org.example.database.DatabaseManager
import org.example.interceptor.AuthInterceptor
import org.example.model.TokenPair
import org.example.redis.RedisClient
import org.example.repository.Users
import org.example.security.JwtCodec
import org.example.service.TokenService
import org.example.web.WebServer
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 双 token 鉴权端到端集成测试：连本地 MySQL 与 Redis，启动真实 WebServer 验证
 * 注册、登录、受保护接口、刷新旋转、注销（access 黑名单）完整链路。
 */
class AuthIntegrationTest {

    private val db = DatabaseManager()
    private val redis = RedisClient()
    private val mapper = ObjectMapper()

    private lateinit var server: WebServer
    private lateinit var tokenService: TokenService
    private lateinit var username: String

    @BeforeTest
    fun setUp() {
        username = "itest_${System.nanoTime()}"
        LoggerFactory.configure(LogConfig(targets = emptyList())) // 静默日志，避免测试写文件
        transaction(db.exposedDatabase) { SchemaUtils.create(Users) }

        tokenService = TokenService(
            redis,
            JwtCodec("integration-test-secret-0123456789abcdef"),
            accessTtlSeconds = 900,
            refreshTtlSeconds = 604800,
        )

        val context = AppContext()
            .provide(db)
            .provide(tokenService)
            .provideValue(Int::class.java, 500)
            .scan("org.example")

        server = WebServer(0)
            .addInterceptor(AuthInterceptor(tokenService))
            .register(context.get(AuthController::class.java))
            .register(context.get(UserController::class.java))
            .start()
    }

    @AfterTest
    fun tearDown() {
        server.stop()
        transaction(db.exposedDatabase) {
            val ids = Users.selectAll()
                .where { Users.username eq username }
                .map { it[Users.id] }
            if (ids.isNotEmpty()) {
                Users.deleteWhere { Users.id inList ids }
            }
        }
        LoggerFactory.configure(LogConfig())
        db.close()
        redis.close()
    }

    @Test
    fun `注册登录后 access token 可访问受保护接口`() {
        assertEquals(201, register().first)

        val (loginStatus, loginBody) = login()
        assertEquals(200, loginStatus)
        val pair = parseTokenPair(loginBody)

        val (meStatus, meBody) = get("/api/me", pair.accessToken)
        assertEquals(200, meStatus)
        assertTrue(meBody.contains(""""username":"$username""""), "实际响应: $meBody")
    }

    @Test
    fun `无 token 访问受保护接口返回 401`() {
        val (status, body) = get("/api/me")
        assertEquals(401, status)
        assertTrue(body.contains("未登录"), "实际响应: $body")
    }

    @Test
    fun `无效 access token 访问受保护接口返回 401`() {
        val (status, _) = get("/api/me", "invalid.token.value")
        assertEquals(401, status)
    }

    @Test
    fun `密码错误登录返回 401`() {
        register()
        val (status, _) = post("/api/auth/login", """{"username":"$username","password":"wrong-pass"}""")
        assertEquals(401, status)
    }

    @Test
    fun `重复用户名注册返回 400`() {
        assertEquals(201, register().first)
        assertEquals(400, register().first)
    }

    @Test
    fun `refresh 换取新 token 后旧 refresh 作废`() {
        register()
        val pair = parseTokenPair(login().second)

        val (refreshStatus, refreshBody) = post("/api/auth/refresh", """{"refreshToken":"${pair.refreshToken}"}""")
        assertEquals(200, refreshStatus)
        val newPair = parseTokenPair(refreshBody)
        assertNotEquals(pair.refreshToken, newPair.refreshToken, "旋转后 refresh 应更换")
        assertNotEquals(pair.accessToken, newPair.accessToken, "刷新后 access 应更换")

        // 旧 refresh 已作废，再用应 401
        val (oldStatus, _) = post("/api/auth/refresh", """{"refreshToken":"${pair.refreshToken}"}""")
        assertEquals(401, oldStatus)
    }

    @Test
    fun `注销后 access 与 refresh 均失效`() {
        register()
        val pair = parseTokenPair(login().second)

        // 注销：access 从 header 传、refresh 从 body 传
        val (logoutStatus, _) = post("/api/auth/logout", """{"refreshToken":"${pair.refreshToken}"}""", pair.accessToken)
        assertEquals(200, logoutStatus)

        // access 已进黑名单，访问受保护接口应 401
        val (meStatus, _) = get("/api/me", pair.accessToken)
        assertEquals(401, meStatus)

        // refresh 已删除，刷新应 401
        val (refreshStatus, _) = post("/api/auth/refresh", """{"refreshToken":"${pair.refreshToken}"}""")
        assertEquals(401, refreshStatus)
    }

    @Test
    fun `注册成功不自动登录`() {
        val (regStatus, regBody) = register()
        assertEquals(201, regStatus)
        assertTrue(regBody.contains("注册成功"), "实际响应: $regBody")
        // 注册响应不含 token，需显式登录
        assertTrue(!regBody.contains("accessToken"), "注册不应返回 token: $regBody")
    }

    // ---- HTTP 辅助 ----

    private fun register(): Pair<Int, String> =
        post("/api/auth/register", """{"username":"$username","password":"123456"}""")

    private fun login(): Pair<Int, String> =
        post("/api/auth/login", """{"username":"$username","password":"123456"}""")

    private fun get(path: String, token: String? = null): Pair<Int, String> =
        request("GET", path, null, token)

    private fun post(path: String, body: String, token: String? = null): Pair<Int, String> =
        request("POST", path, body, token)

    private fun request(method: String, path: String, body: String?, token: String?): Pair<Int, String> {
        val conn = URI("http://localhost:${server.actualPort()}$path").toURL().openConnection() as HttpURLConnection
        conn.requestMethod = method
        if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText() ?: ""
        conn.disconnect()
        return status to text
    }

    private fun parseTokenPair(json: String): TokenPair {
        val data = mapper.readTree(json).get("data")
        return TokenPair(data.get("accessToken").asText(), data.get("refreshToken").asText())
    }
}
