package org.example.logger

import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * 日志输出目标抽象：定义日志写到哪里（控制台、文件、网络等）的统一契约。
 *
 * 职责：
 * - 屏蔽"日志写到哪儿"的具体实现差异，让 [Logger] 只面向接口编程；
 * - 新增目标类型只需实现本接口（必要时重写 [close]），无需改动 [Logger] 的任何逻辑。
 *
 * 使用场景：
 * - 内置实现：[ConsoleTarget]（控制台）、[FileTarget]（按天滚动文件）；
 * - 扩展场景：自行实现发送到远程日志服务、消息队列等自定义目标，并注入 [LogConfig.targets]。
 *
 * 典型用法：
 * ```kotlin
 * class UdpTarget(private val host: String) : LogTarget {
 *     override fun write(record: LogRecord, formatted: String) {
 *         // 发送 formatted 到 UDP 服务
 *     }
 * }
 * LoggerFactory.configure(LogConfig(targets = listOf(UdpTarget("10.0.0.8"))))
 * ```
 *
 * 注意事项：
 * - 多个目标共享同一份 [LogRecord] 与格式化文本，同一日志会依次写入每个目标；
 * - [write] 与 [close] 的调用线程由调用方决定；若目标实现内部持有可变状态，需自行保证线程安全。
 */
interface LogTarget {
    /**
     * 写出一条日志。
     *
     * 实现方应把 [formatted] 文本以追加方式输出到各自的目标介质。
     * 资源释放由调用方通过 [close] 统一负责，本方法不处理资源释放。
     *
     * @param record 原始日志记录，包含时间戳、级别、名称、消息等结构化信息；不可为 null。
     * @param formatted 已由 [LogFormatter] 格式化好的整行文本（末尾不含换行符）；不可为 null。
     * @return 无返回值
     * @throws 实现方可在输出失败时抛出异常（如 IO 异常），由调用方决定如何处理。
     */
    fun write(record: LogRecord, formatted: String)

    /**
     * 释放本目标占用的资源（如文件句柄、网络连接）。
     *
     * 默认提供空实现，无资源需要释放的实现可不必重写；关闭后目标通常不应再被写入。
     *
     * @return 无返回值
     * @throws 释放失败时实现方可抛出异常；调用方通常应在应用退出流程中调用。
     */
    fun close() {}
}

/**
 * 输出到控制台（标准输出）的日志目标。
 *
 * 职责：把格式化后的日志文本通过 `println` 打印到标准输出，是最简单的开箱即用目标，
 * 常与 [FileTarget] 组合用于开发期观察日志。
 *
 * 使用场景：
 * - [LogConfig.targets] 中作为默认目标之一；
 * - 需要同时在屏幕上查看日志时的首选目标。
 *
 * 典型用法：
 * ```kotlin
 * LoggerFactory.configure(LogConfig(targets = listOf(ConsoleTarget())))
 * logger.info { "这行会打印到控制台" }
 * ```
 *
 * 注意事项：
 * - 本类无状态、线程安全，任意线程调用均可；
 * - 无需释放资源，[close] 保持默认空实现即可。
 */
class ConsoleTarget : LogTarget {
    override fun write(record: LogRecord, formatted: String) {
        println(formatted)
    }
}

/**
 * 输出到文件的日志目标，按天滚动：每天一个文件，文件名在基础名后插入日期，如 `logger-2026-08-11.log`。
 *
 * 职责：
 * - 把日志文本以追加模式写入本地文件，并把日志按天拆分到不同文件，便于按日期归档和排查；
 * - 当天内复用同一个文件句柄，避免反复开关文件带来的性能开销；
 * - 跨天写入时自动关闭旧文件、创建新日期的文件，无需外部干预。
 *
 * 使用场景：
 * - [LogConfig.targets] 中作为默认目标之一，与 [ConsoleTarget] 组合实现"控制台 + 文件"双输出；
 * - 需要持久化日志、按天分文件的任何本地文件输出需求。
 *
 * 典型用法：
 * ```kotlin
 * LoggerFactory.configure(
 *     LogConfig(targets = listOf(ConsoleTarget(), FileTarget("logs/logger.log"))),
 * )
 * ```
 * 2026-08-11 的日志会写入 `logs/logger-2026-08-11.log`。
 *
 * 注意事项：
 * - 使用追加模式（`append = true`），同一天多次运行进程都写入同一个日期文件；
 * - 写日志后立即 [flush] 落盘，保证内容立即可见，但会牺牲一定吞吐；
 * - 文件句柄在跨天切换或显式调用 [close] 时才关闭；应用退出前请通过 [LoggerFactory.closeAll] 释放，避免缓冲内容丢失；
 * - 本类持有可变状态（当前日期与句柄），但 [write] 与 [close] 均以 `@Synchronized` 保护，
 *   多线程并发写日志时写内容、换行、flush 为原子操作，跨天滚动/首次打开也不会出现句柄竞态。
 *
 * @property basePath 日志文件基础路径（如 `logs/logger.log`）。实际写入时会在扩展名前插入日期，形成按天文件名。
 * @property retentionDays 按天日志文件保留天数，跨天滚动时清理更早的文件；默认 [DEFAULT_RETENTION_DAYS]。
 */
class FileTarget(
    private val basePath: String,
    private val retentionDays: Int = DEFAULT_RETENTION_DAYS,
) : LogTarget {

    /** 日期格式化器：`yyyy-MM-dd`（当前预留，按天文件名实际由 [datePath] 字符串拼接生成） */
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** 时间戳格式化器：`yyyy-MM-dd HH:mm:ss.SSS`，用于会话分割线中的时间 */
    private val timestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    /** 当前已打开文件对应的日期；为 null 表示尚未打开任何文件 */
    private var currentDate: LocalDate? = null

    /** 当前日期文件的写入器；为 null 表示已关闭 */
    private var writer: BufferedWriter? = null

    /**
     * 把一条日志写入当天的日期文件。
     *
     * 首次写入或发现日期已跨天时，会自动滚动到新文件再写入；写入后立即刷新到磁盘。
     *
     * @param record 原始日志记录；本实现未直接使用其字段，仅用于保持接口签名一致。
     * @param formatted 已格式化好的整行日志文本（末尾不含换行符）。
     * @return 无返回值
     * @throws 若目标文件不可写或磁盘 I/O 失败，会抛出 [java.io.IOException] 及其子类。
     */
    @Synchronized
    override fun write(record: LogRecord, formatted: String) {
        val today = LocalDate.now()
        if (currentDate != today) {
            rollTo(today) // 首次写入或跨天时，打开当天的文件
        }
        writer?.write(formatted)
        writer?.newLine()
        writer?.flush() // 即时落盘，保证内容立即可见
    }

    /**
     * 关闭当前文件句柄并复位内部状态。
     *
     * 关闭后再次调用 [write] 会重新按当天日期打开文件；重复调用安全（空指针保护）。
     *
     * @return 无返回值
     * @throws 关闭底层写入器时若发生 I/O 异常会向上传播。
     */
    @Synchronized
    override fun close() {
        writer?.close()
        writer = null
        currentDate = null
    }

    /**
     * 关闭旧文件，打开指定日期的新文件；若该日期文件已有内容，先写入会话分割线。
     */
    private fun rollTo(date: LocalDate) {
        writer?.close()
        val file = File(datePath(date))
        file.parentFile?.mkdirs() // 自动创建父目录
        val w = BufferedWriter(FileWriter(file, true)) // append = true，追加模式
        writer = w
        // 文件已有内容（同一天重启或跨天续写）时，先写分割线标记新的日志会话
        if (file.length() > 0) {
            w.write("==================== 日志会话重新启动 ${LocalDateTime.now().format(timestampFormat)} ====================")
            w.newLine()
            w.flush()
        }
        currentDate = date
        cleanupExpiredLogs(date) // 跨天滚动时清理过期日志
    }

    /**
     * 在扩展名前插入日期生成按天文件名：`logger.log` -> `logger-2026-08-11.log`。
     * 无扩展名时直接追加日期后缀。
     */
    private fun datePath(date: LocalDate): String {
        val dot = basePath.lastIndexOf('.')
        return if (dot >= 0) {
            basePath.substring(0, dot) + "-" + date + basePath.substring(dot)
        } else {
            "$basePath-$date"
        }
    }

    /** 清理早于保留天数的按天日志文件；匹配 baseName-YYYY-MM-DD.ext 命名 */
    private fun cleanupExpiredLogs(today: LocalDate) {
        val baseFile = File(basePath)
        val dir = baseFile.parentFile ?: return
        val baseName = baseFile.name.substringBeforeLast('.')
        val ext = baseFile.name.substringAfterLast('.', "")
        dir.listFiles()?.forEach { file ->
            val name = file.name
            if (!name.startsWith("$baseName-") || !name.endsWith(".$ext")) return@forEach
            val fileDate = try {
                LocalDate.parse(name.removePrefix("$baseName-").removeSuffix(".$ext"))
            } catch (e: DateTimeParseException) {
                return@forEach // 不是按天日期命名的文件，跳过
            }
            if (fileDate.isBefore(today.minusDays(retentionDays.toLong()))) {
                file.delete()
            }
        }
    }

    companion object {
        /** 按天日志文件默认保留天数 */
        const val DEFAULT_RETENTION_DAYS = 7
    }
}
