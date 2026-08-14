package org.example

import org.example.database.DatabaseConfig
import org.example.database.DatabaseManager
import org.example.repository.MessageRepository
import org.example.repository.Messages
import org.example.service.MessageService
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 连本地 MySQL（从 database 模块配置读取）的集成测试，测试后清理新增记录 */
class MessageServiceTest {

    private val db = DatabaseManager(DatabaseConfig.load())
    private val repo = MessageRepository(db)
    private val service = MessageService(repo)

    @BeforeTest
    fun createTable() {
        transaction(db.exposedDatabase) { SchemaUtils.create(Messages) }
    }

    @AfterTest
    fun close() = db.close()

    @Test
    fun `addMessage 正常返回并去除首尾空白`() {
        val message = service.addMessage("  你好  ")
        assertEquals("你好", message.text)

        cleanup(listOf(message.id))
    }

    @Test
    fun `空或空白文本抛异常`() {
        assertFailsWith<IllegalArgumentException> { service.addMessage("") }
        assertFailsWith<IllegalArgumentException> { service.addMessage("   ") }
    }

    @Test
    fun `超长文本抛异常`() {
        assertFailsWith<IllegalArgumentException> { service.addMessage("x".repeat(501)) }
    }

    @Test
    fun `listMessages 按加入顺序返回`() {
        val before = service.count()
        val a = service.addMessage("a")
        val b = service.addMessage("b")

        // 自增 id 保证新插入的两条是末尾两条，且按 id 升序
        assertEquals(before + 2, service.count())
        assertEquals(listOf("a", "b"), service.listMessages().takeLast(2).map { it.text })

        cleanup(listOf(a.id, b.id))
    }

    /** 按 id 删除本测试新增的记录，避免污染表 */
    private fun cleanup(ids: List<Long>) {
        transaction(db.exposedDatabase) {
            Messages.deleteWhere { Messages.id inList ids }
        }
    }
}
