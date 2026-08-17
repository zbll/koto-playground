package org.example.monitor

import org.example.container.annotation.Component
import java.lang.management.ManagementFactory

/** 堆内存监控：采样已用/最大堆大小（MB） */
@Component
class MemoryMonitor : RuntimeMonitor {

    override fun sample(): String? {
        val usage = ManagementFactory.getMemoryMXBean().heapMemoryUsage
        val max = if (usage.max > 0) "${usage.max / 1024 / 1024}M" else "?M"
        return "heap=${usage.used / 1024 / 1024}M/$max"
    }
}
