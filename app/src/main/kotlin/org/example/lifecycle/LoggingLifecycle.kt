package org.example.lifecycle

import org.example.logger.FileTarget
import org.example.logger.Logger
import org.example.logger.LoggerFactory

/**
 * 日志系统生命周期：启动时配置全局 logger 并创建独立运行日志 logger，关闭时释放日志资源。
 *
 * 必须最先启动（其他生命周期组件的日志依赖 [logger]）；关闭时最后执行（保证日志持续可用）。
 */
class LoggingLifecycle : Lifecycle {

    /** 全局业务 logger，[start] 后可用 */
    lateinit var logger: Logger
        private set

    /** 独立运行日志 logger（记录未捕获异常与应用生命周期事件），[start] 后可用 */
    lateinit var runtimeLogger: Logger
        private set

    private lateinit var runtimeLog: FileTarget

    override fun start() {
        LoggerFactory.configureDefault()
        logger = LoggerFactory.getLogger()
        runtimeLog = FileTarget("logs/runtime.log")
        runtimeLogger = LoggerFactory.getLogger("runtime", listOf(runtimeLog))
    }

    override fun stop() {
        runtimeLog.close()
        LoggerFactory.closeAll()
    }
}
