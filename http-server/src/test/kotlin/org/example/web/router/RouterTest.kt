package org.example.web.router

import com.sun.net.httpserver.HttpExchange
import org.example.web.ErrorHandler
import org.example.web.RequestContext
import org.example.web.Response
import org.example.web.UnauthorizedException
import org.example.web.annotation.AUTH_USER_ATTRIBUTE
import org.example.web.annotation.Auth
import org.example.web.annotation.DeleteMapping
import org.example.web.annotation.GetMapping
import org.example.web.annotation.PatchMapping
import org.example.web.annotation.PathVariable
import org.example.web.annotation.PostMapping
import org.example.web.annotation.PutMapping
import org.example.web.annotation.RequestMapping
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

/** 带类级路径前缀的 controller：方法路径自动拼接 /api */
@RequestMapping("/api")
private class ApiController {

    @GetMapping("/items")
    fun items(): Response = Response(200, "api-items")
}

/** 使用 PUT/DELETE/PATCH 方法注解的 controller */
private class RestController {

    @PutMapping("/resource")
    fun update(): Response = Response(200, "updated")

    @DeleteMapping("/resource")
    fun delete(): Response = Response(200, "deleted")

    @PatchMapping("/resource")
    fun patch(): Response = Response(200, "patched")
}

/** 路径参数测试：@PathVariable 从路由模板占位符绑定 */
private class PathController {

    @GetMapping("/user/{id}")
    fun getUser(@PathVariable("id") id: Long): Response =
        Response(200, """{"id":$id}""")

    @GetMapping("/user/name/{name}")
    fun getByName(@PathVariable("name") name: String): Response =
        Response(200, """{"name":"$name"}""")

    @GetMapping("/user/{id}/posts/{postId}")
    fun getPost(@PathVariable("id") id: Long, @PathVariable("postId") postId: Long): Response =
        Response(200, """{"userId":$id,"postId":$postId}""")
}

/** 静态路径与模板路径共存：/user/list 应优先命中静态路由 */
private class UserController {

    @GetMapping("/user/list")
    fun list(): Response = Response(200, "list")

    @GetMapping("/user/{id}")
    fun get(@PathVariable("id") id: Long): Response = Response(200, """{"id":$id}""")
}

/** @Auth 方法级标注：仅该方法要求认证 */
private class AuthMethodController {

    @Auth
    @GetMapping("/me")
    fun me(): Response = Response(200, "me")

    @GetMapping("/public")
    fun public(): Response = Response(200, "public")
}

/** @Auth 类级标注：类内全部方法要求认证 */
@Auth
private class AuthClassController {

    @GetMapping("/admin")
    fun admin(): Response = Response(200, "admin")
}

/** controller 内部主动抛 UnauthorizedException（如权限校验） */
private class ThrowingAuthController {

    @GetMapping("/denied")
    fun denied(): Response {
        throw UnauthorizedException("无权访问")
    }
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

    @Test
    fun `类级前缀拼接方法路径`() {
        val router = Router().apply { register(ApiController()) }
        assertEquals(200, router.dispatch("GET", "/api/items", null).status)
        assertEquals("api-items", router.dispatch("GET", "/api/items", null).body)
        // 未加前缀的原始路径不应命中
        assertEquals(404, router.dispatch("GET", "/items", null).status)
    }

    @Test
    fun `PUT DELETE PATCH 注解可注册并分发`() {
        val router = Router().apply { register(RestController()) }
        assertEquals("updated", router.dispatch("PUT", "/resource", null).body)
        assertEquals("deleted", router.dispatch("DELETE", "/resource", null).body)
        assertEquals("patched", router.dispatch("PATCH", "/resource", null).body)
        // 未注册的 GET 应 404
        assertEquals(404, router.dispatch("GET", "/resource", null).status)
    }

    @Test
    fun `类级前缀下路由冲突检测`() {
        assertFailsWith<IllegalArgumentException> {
            Router().apply {
                register(ApiController())
                register(ApiController())
            }
        }
    }

    @Test
    fun `自定义 errorHandler 覆盖 404 返回值`() {
        val custom = object : ErrorHandler {
            override fun notFound(exchange: HttpExchange?): Response =
                Response(404, """{"error":"自定义 not found"}""")
        }
        val router = Router().apply {
            errorHandler(custom)
            register(FakeController())
        }
        val response = router.dispatch("GET", "/nope", null)
        assertEquals(404, response.status)
        assertEquals("""{"error":"自定义 not found"}""", response.body)
    }

    @Test
    fun `dispatch 命中路径参数并注入`() {
        val router = Router().apply { register(PathController()) }
        val response = router.dispatch("GET", "/user/42", null)
        assertEquals(200, response.status)
        assertEquals("""{"id":42}""", response.body)
    }

    @Test
    fun `路径参数绑定为 String 类型`() {
        val router = Router().apply { register(PathController()) }
        val response = router.dispatch("GET", "/user/name/张三", null)
        assertEquals(200, response.status)
        assertEquals("""{"name":"张三"}""", response.body)
    }

    @Test
    fun `多路径参数同时注入`() {
        val router = Router().apply { register(PathController()) }
        val response = router.dispatch("GET", "/user/7/posts/99", null)
        assertEquals(200, response.status)
        assertEquals("""{"userId":7,"postId":99}""", response.body)
    }

    @Test
    fun `静态路径优先于模板路径`() {
        val router = Router().apply { register(UserController()) }
        assertEquals("list", router.dispatch("GET", "/user/list", null).body)
        assertEquals("""{"id":42}""", router.dispatch("GET", "/user/42", null).body)
    }

    @Test
    fun `路径段数不符返回 404`() {
        val router = Router().apply { register(PathController()) }
        // /user/42/posts 是 3 段，路由模板只有 /user/{id} 2 段
        assertEquals(404, router.dispatch("GET", "/user/42/posts", null).status)
        // 模板未匹配的路径也不命中
        assertEquals(404, router.dispatch("GET", "/user", null).status)
    }

    @Test
    fun `路径参数类型错误返回 400`() {
        val router = Router().apply { register(PathController()) }
        assertEquals(400, router.dispatch("GET", "/user/abc", null).status)
    }

    @Test
    fun `@PathVariable 参数类型非法时注册抛异常`() {
        assertFailsWith<IllegalArgumentException> {
            Router().apply { register(InvalidPathController()) }
        }
    }

    @Test
    fun `@Auth 路由未认证返回 401`() {
        val router = Router().apply { register(AuthMethodController()) }
        assertEquals(401, router.dispatch("GET", "/me", null).status)
    }

    @Test
    fun `@Auth 路由带认证标记返回 200`() {
        val router = Router().apply { register(AuthMethodController()) }
        try {
            RequestContext.setAttribute(AUTH_USER_ATTRIBUTE, 42L)
            val response = router.dispatch("GET", "/me", null)
            assertEquals(200, response.status)
            assertEquals("me", response.body)
        } finally {
            RequestContext.clear()
        }
    }

    @Test
    fun `类级 @Auth 覆盖类内全部方法`() {
        val router = Router().apply { register(AuthClassController()) }
        assertEquals(401, router.dispatch("GET", "/admin", null).status)
    }

    @Test
    fun `未标注 @Auth 的路由不受认证限制`() {
        val router = Router().apply { register(AuthMethodController()) }
        assertEquals(200, router.dispatch("GET", "/public", null).status)
    }

    @Test
    fun `自定义 errorHandler 覆盖 unauthorized 分支`() {
        val custom = object : ErrorHandler {
            override fun unauthorized(exchange: HttpExchange?): Response =
                Response(401, """{"error":"请先登录"}""")
        }
        val router = Router().apply {
            errorHandler(custom)
            register(AuthMethodController())
        }
        val response = router.dispatch("GET", "/me", null)
        assertEquals(401, response.status)
        assertEquals("""{"error":"请先登录"}""", response.body)
    }

    @Test
    fun `controller 抛 UnauthorizedException 转 401`() {
        val router = Router().apply { register(ThrowingAuthController()) }
        assertEquals(401, router.dispatch("GET", "/denied", null).status)
    }
}

/** @PathVariable 标注 DTO 类型：签名校验应在注册时拒绝 */
private class InvalidPathController {

    @GetMapping("/user/{id}")
    fun get(@PathVariable("id") id: Any): Response = Response(200, "ok")
}
