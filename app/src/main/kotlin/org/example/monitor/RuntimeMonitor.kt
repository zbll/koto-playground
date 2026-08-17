package org.example.monitor

/**
 * 运行时状态监控接口：采样一项 JVM 运行指标，返回可记录到日志的文本。
 *
 * 实现类各自关注一类指标（内存 / 线程 / GC 等），可插拔组合；
 * 由 [RuntimeMonitorScheduler] 统一调度，把采样结果写入运行日志。
 */
interface RuntimeMonitor {

    /**
     * 采样一次指标。
     *
     * @return 指标描述文本（如 `heap=256M/512M`）；采样失败返回 null 表示本次跳过
     */
    fun sample(): String?
}
