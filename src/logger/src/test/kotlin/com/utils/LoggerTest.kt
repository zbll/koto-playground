package com.utils

import java.io.File
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 收集型输出目标：把收到的日志行存入列表，用于断言
 */
private class CollectTarget : LogTarget {
    val lines = mutableListOf<String>()
    override fun write(record: LogRecord, formatted: String) {
        lines += formatted
    }
}

class LoggerTest {

    @Test
    fun `低于最小级别的日志被过滤`() {
        val target = CollectTarget()
        val logger = Logger("t", LogLevel.INFO, listOf(target))

        logger.debug { "不应输出" }
        logger.info { "应输出" }

        assertEquals(1, target.lines.size)
        assertTrue(target.lines.single().endsWith("t: 应输出"))
    }

    @Test
    fun `消息 lambda 在级别被过滤时不执行`() {
        val target = CollectTarget()
        val logger = Logger("t", LogLevel.INFO, listOf(target))
        var called = false

        logger.debug {
            called = true
            "不应触发"
        }

        assertFalse(called)
        assertTrue(target.lines.isEmpty())
    }

    @Test
    fun `FileTarget 首次写入时才创建文件，并按日期命名`(@TempDir tempDir: Path) {
        val target = FileTarget(File(tempDir.toString(), "sub/logger.log").path)
        // 实际文件名在扩展名前插入当天日期
        val expected = File(tempDir.toString(), "sub/logger-${LocalDate.now()}.log")

        // 构造后未写入，文件不应存在
        assertFalse(expected.exists())

        target.write(LogRecord(LocalDateTime.now(), LogLevel.INFO, "t", "hello"), "[INFO] t: hello")
        assertTrue(expected.exists())
        assertTrue(expected.readText().contains("[INFO] t: hello"))

        target.close()
    }

    @Test
    fun `同一天内多次写入追加到同一文件`(@TempDir tempDir: Path) {
        val target = FileTarget(File(tempDir.toString(), "app.log").path)
        val expected = File(tempDir.toString(), "app-${LocalDate.now()}.log")

        target.write(LogRecord(LocalDateTime.now(), LogLevel.INFO, "t", "first"), "[INFO] t: first")
        target.write(LogRecord(LocalDateTime.now(), LogLevel.ERROR, "t", "second"), "[ERROR] t: second")

        val text = expected.readText()
        assertTrue(text.contains("[INFO] t: first"), "实际内容: $text")
        assertTrue(text.contains("[ERROR] t: second"), "实际内容: $text")

        target.close()
    }

    @Test
    fun `closeAll 写入一条明确的关闭日志`() {
        val target = CollectTarget()
        LoggerFactory.configure(LogConfig(targets = listOf(target)))
        try {
            LoggerFactory.closeAll()
            assertTrue(target.lines.any { it.contains("日志系统已关闭") })
        } finally {
            LoggerFactory.configure(LogConfig()) // 恢复默认配置，避免影响其他测试
        }
    }
}
