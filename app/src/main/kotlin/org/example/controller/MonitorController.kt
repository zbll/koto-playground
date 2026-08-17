package org.example.controller

import org.example.web.annotation.Controller
import org.example.monitor.GcMonitor
import org.example.monitor.MemoryMonitor
import org.example.monitor.ThreadMonitor
import org.example.web.ApiResult
import org.example.web.Response
import org.example.web.annotation.GetMapping
import org.example.web.annotation.RequestMapping

/**
 * 运行时状态监控接口：GET /api/monitor 返回当前 JVM 内存/线程/GC 状态。
 * 各指标由 [MemoryMonitor] / [ThreadMonitor] / [GcMonitor] 采集，容器自动装配。
 */
@Controller
@RequestMapping("/api")
class MonitorController(
    private val memoryMonitor: MemoryMonitor,
    private val threadMonitor: ThreadMonitor,
    private val gcMonitor: GcMonitor,
) {

    @GetMapping("/monitor")
    fun monitor(): Response {
        val data = mapOf(
            "heap" to memoryMonitor.sample(),
            "threads" to threadMonitor.sample(),
            "gc" to gcMonitor.sample(),
        )
        return ApiResult.ok(data).toResponse()
    }
}
