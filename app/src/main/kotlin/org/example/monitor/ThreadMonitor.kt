package org.example.monitor

import org.example.container.annotation.Component
import java.lang.management.ManagementFactory

/** 线程监控：采样当前活动线程数 */
@Component
class ThreadMonitor : RuntimeMonitor {

    override fun sample(): String? = "threads=${ManagementFactory.getThreadMXBean().threadCount}"
}
