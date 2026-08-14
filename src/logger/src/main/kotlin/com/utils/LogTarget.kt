package com.utils

import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 日志输出目标抽象。
 * 新增目标类型只需实现该接口，无需改动 Logger。
 */
interface LogTarget {
    /** 写一条日志；formatted 为已格式化好的整行文本 */
    fun write(record: LogRecord, formatted: String)

    /** 释放资源；默认空实现，不需要资源的实现可不必重写 */
    fun close() {}
}

/** 输出到控制台 */
class ConsoleTarget : LogTarget {
    override fun write(record: LogRecord, formatted: String) {
        println(formatted)
    }
}

/**
 * 输出到文件，按天滚动：每天一个文件，文件名在基础名后插入日期，如 logger-2026-08-11.log。
 * 当天内复用同一个文件句柄，跨天写入时自动关闭旧文件、创建新日期的文件。
 * 使用追加模式，同一天多次运行都写入同一个日期文件。
 */
class FileTarget(private val basePath: String) : LogTarget {

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    private var currentDate: LocalDate? = null
    private var writer: BufferedWriter? = null

    override fun write(record: LogRecord, formatted: String) {
        val today = LocalDate.now()
        if (currentDate != today) {
            rollTo(today) // 首次写入或跨天时，打开当天的文件
        }
        writer?.write(formatted)
        writer?.newLine()
        writer?.flush() // 即时落盘，保证内容立即可见
    }

    override fun close() {
        writer?.close()
        writer = null
        currentDate = null
    }

    /** 关闭旧文件，打开指定日期的新文件 */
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
    }

    /** 在扩展名前插入日期：logger.log -> logger-2026-08-11.log */
    private fun datePath(date: LocalDate): String {
        val dot = basePath.lastIndexOf('.')
        return if (dot >= 0) {
            basePath.substring(0, dot) + "-" + date + basePath.substring(dot)
        } else {
            "$basePath-$date"
        }
    }
}
