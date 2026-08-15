package org.example.logger

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogFormatterTest {

    @Test
    fun `格式化输出符合统一格式`() {
        val record = LogRecord(
            timestamp = LocalDateTime.of(2026, 8, 11, 16, 20, 33, 123_000_000),
            level = LogLevel.INFO,
            loggerName = "demo",
            message = "用户登录成功",
        )

        val formatted = LogFormatter.format(record)

        assertTrue(
            Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3} \[INFO\] demo: 用户登录成功$""")
                .matches(formatted),
            "实际输出: $formatted",
        )
    }

    @Test
    fun `字段相同的 LogRecord 相等`() {
        val a = LogRecord(LocalDateTime.of(2026, 8, 11, 12, 0), LogLevel.WARN, "x", "m")
        val b = LogRecord(LocalDateTime.of(2026, 8, 11, 12, 0), LogLevel.WARN, "x", "m")

        assertEquals(a, b)
    }
}
