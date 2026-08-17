package org.example.controller

import org.example.monitor.GcMonitor
import org.example.monitor.MemoryMonitor
import org.example.monitor.ThreadMonitor
import org.example.web.router.Router
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MonitorControllerTest {

    @Test
    fun `monitor 返回内存线程 GC 状态`() {
        val router = Router()
        router.register(MonitorController(MemoryMonitor(), ThreadMonitor(), GcMonitor()))
        val response = router.dispatch("GET", "/api/monitor", null)
        assertEquals(200, response.status)
        val body = response.body
        assertTrue(body.contains("\"heap\""), "实际: $body")
        assertTrue(body.contains("\"threads\""), "实际: $body")
        assertTrue(body.contains("\"gc\""), "实际: $body")
    }
}
