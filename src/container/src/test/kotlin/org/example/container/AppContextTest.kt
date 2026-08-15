package org.example.container

import org.example.container.annotation.Controller
import org.example.container.annotation.Repository
import org.example.container.annotation.Service
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

// ---- 顶层测试样例类：被 scan 收集为 bean ----

@Repository
class FakeRepository

@Service
class FakeService(private val repo: FakeRepository) {
    fun repo(): FakeRepository = repo
}

@Controller
class FakeController(private val service: FakeService) {
    fun service(): FakeService = service
}

/** 外部依赖：无注解，须通过 provide 提供 */
class ExternalDep

@Service
class ExternalService(private val dep: ExternalDep) {
    fun dep(): ExternalDep = dep
}

/** Int 参数带默认值：无 bean 时走默认值 */
@Service
class ConfigService(private val limit: Int = 100) {
    fun limit(): Int = limit
}

@Service
class CircularA(private val b: CircularB)

@Service
class CircularB(private val a: CircularA)

// ---- 测试 ----

class AppContextTest {

    @Test
    fun `扫描并注入构造器依赖链`() {
        val ctx = AppContext().scan("org.example.container")
        val controller = ctx.get(FakeController::class.java)
        assertEquals(FakeRepository::class.java, controller.service().repo().javaClass)
    }

    @Test
    fun `同类型返回单例`() {
        val ctx = AppContext().scan("org.example.container")
        assertSame(ctx.get(FakeService::class.java), ctx.get(FakeService::class.java))
    }

    @Test
    fun `provide 外部实例注入`() {
        val dep = ExternalDep()
        val ctx = AppContext().provide(dep).scan("org.example.container")
        assertSame(dep, ctx.get(ExternalService::class.java).dep())
    }

    @Test
    fun `provideValue 注入基本类型参数`() {
        val ctx = AppContext()
            .provideValue(Int::class.java, 42)
            .scan("org.example.container")
        assertEquals(42, ctx.get(ConfigService::class.java).limit())
    }

    @Test
    fun `未提供值的基本类型参数抛异常`() {
        val ctx = AppContext().scan("org.example.container")
        assertFailsWith<IllegalStateException> { ctx.get(ConfigService::class.java) }
    }

    @Test
    fun `循环依赖抛异常`() {
        val ctx = AppContext().scan("org.example.container")
        assertFailsWith<IllegalArgumentException> { ctx.get(CircularA::class.java) }
    }

    @Test
    fun `controllers 返回所有 Controller 实例且为单例`() {
        val ctx = AppContext().scan("org.example.container")
        val controllers = ctx.controllers()
        assertEquals(1, controllers.size)
        assertSame(ctx.get(FakeController::class.java), controllers.single())
    }
}
