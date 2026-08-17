package org.example.monitor

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RuntimeMonitorTest {

    @Test
    fun `MemoryMonitor 采样返回堆内存描述`() {
        val sample = MemoryMonitor().sample()
        assertNotNull(sample)
        assertTrue(sample!!.startsWith("heap="), "实际: $sample")
    }

    @Test
    fun `ThreadMonitor 采样返回线程数描述`() {
        val sample = ThreadMonitor().sample()
        assertNotNull(sample)
        assertTrue(sample!!.startsWith("threads="), "实际: $sample")
    }

    @Test
    fun `GcMonitor 采样返回收集器统计`() {
        val sample = GcMonitor().sample()
        assertNotNull(sample)
        assertTrue(sample!!.isNotEmpty(), "GC 统计不应为空")
    }
}
