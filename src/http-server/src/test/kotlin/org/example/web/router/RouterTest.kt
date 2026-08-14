package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import org.example.web.Response
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PostMapping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 测试用假 controller：验证注解路由的注册与分发 */
private class FakeController {

    @GetMapping("/")
    fun index(): Response = Response(200, "index")

    @GetMapping("/items")
    fun items(): Response = Response(200, """{"items":[]}""")

    @PostMapping("/items")
    fun create(exchange: HttpExchange?): Response = Response(201, "created")
}

class RouterTest {

    private val router = Router().apply { register(FakeController()) }

    @Test
    fun `dispatch 命中无参 GET 方法`() {
        val response = router.dispatch("GET", "/", null)
        assertEquals(200, response.status)
        assertEquals("index", response.body)
    }

    @Test
    fun `dispatch 命中带参 POST 方法`() {
        val response = router.dispatch("POST", "/items", null)
        assertEquals(201, response.status)
        assertEquals("created", response.body)
    }

    @Test
    fun `dispatch 未命中返回 404`() {
        assertEquals(404, router.dispatch("GET", "/nope", null).status)
        // 路径存在但方法不匹配：/ 只注册了 GET，POST 应 404
        assertEquals(404, router.dispatch("POST", "/", null).status)
    }

    @Test
    fun `register 重复路由抛异常`() {
        assertFailsWith<IllegalArgumentException> {
            Router().apply {
                register(FakeController())
                register(FakeController())
            }
        }
    }
}
