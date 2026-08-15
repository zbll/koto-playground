package org.example.logger

import java.io.File
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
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
    fun `已有内容的日志文件重新打开时写入分割线`(@TempDir tempDir: Path) {
        val path = File(tempDir.toString(), "restart.log").path
        val expected = File(tempDir.toString(), "restart-${LocalDate.now()}.log")

        // 第一次会话：写一条日志后关闭
        FileTarget(path).apply {
            write(LogRecord(LocalDateTime.now(), LogLevel.INFO, "t", "first"), "[INFO] t: first")
            close()
        }

        // 第二次会话（模拟重启）：再次打开写日志，应先出现分割线
        FileTarget(path).apply {
            write(LogRecord(LocalDateTime.now(), LogLevel.INFO, "t", "second"), "[INFO] t: second")
            close()
        }

        val lines = expected.readText().split("\n").filter { it.isNotEmpty() }
        assertEquals(listOf(
            "[INFO] t: first",
            lines[1],
            "[INFO] t: second",
        ), lines)
        assertTrue(lines[1].contains("日志会话重新启动"), "实际内容: $lines")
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

    @Test
    fun `多线程并发写入时日志行保持完整`(@TempDir tempDir: Path) {
        val target = FileTarget(File(tempDir.toString(), "concurrent.log").path)
        val threads = 8
        val perThread = 100
        val startLatch = CountDownLatch(1)
        val workers = (0 until threads).map { t ->
            Thread {
                startLatch.await()
                repeat(perThread) { i ->
                    val msg = "thread-$t-line-$i"
                    target.write(LogRecord(LocalDateTime.now(), LogLevel.INFO, "t", msg), "[INFO] t: $msg")
                }
            }
        }
        workers.forEach { it.start() }
        startLatch.countDown()
        workers.forEach { it.join() }
        target.close()

        val file = File(tempDir.toString(), "concurrent-${LocalDate.now()}.log")
        val expected = (0 until threads).flatMap { t ->
            (0 until perThread).map { i -> "[INFO] t: thread-$t-line-$i" }
        }.toSet()
        assertEquals(expected, file.readLines().toSet())
    }
}
