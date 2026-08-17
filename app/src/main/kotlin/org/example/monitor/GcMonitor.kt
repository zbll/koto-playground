package org.example.monitor

import org.example.container.annotation.Component
import java.lang.management.ManagementFactory

/** GC 监控：采样各收集器的累计次数与耗时 */
@Component
class GcMonitor : RuntimeMonitor {

    override fun sample(): String? =
        ManagementFactory.getGarbageCollectorMXBeans()
            .joinToString(" ") { "${it.name}=${it.collectionCount}(${it.collectionTime}ms)" }
}
