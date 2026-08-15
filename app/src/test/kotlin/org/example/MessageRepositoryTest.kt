package org.example

import org.example.database.DatabaseConfig
import org.example.database.DatabaseManager
import org.example.repository.MessageRepository
import org.example.repository.Messages
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 连本地 MySQL（从 database 模块配置读取）的集成测试，测试后清理新增记录 */
class MessageRepositoryTest {

    private val db = DatabaseManager(DatabaseConfig.load())
    private val repo = MessageRepository(db)

    @BeforeTest
    fun createTable() {
        transaction(db.exposedDatabase) { SchemaUtils.create(Messages) }
    }

    @AfterTest
    fun close() = db.close()

    @Test
    fun `add 持久化记录并能查询`() {
        val before = repo.count()
        val message = repo.add("a")

        assertEquals("a", message.text)
        assertEquals(before + 1, repo.count())
        assertTrue(repo.all().any { it.id == message.id }, "all 应能查到新增记录")

        cleanup(listOf(message.id))
    }

    @Test
    fun `并发 add 不丢失数据且 id 唯一`() {
        // 记录插入前最大 id 作为筛选/清理阈值（count 会因历史遗留数据失真，不可用）
        val beforeMaxId = transaction(db.exposedDatabase) {
            Messages.selectAll().orderBy(Messages.id, SortOrder.DESC)
                .limit(1).map { it[Messages.id] }.firstOrNull() ?: 0L
        }
        val threads = (1..8).map { n ->
            Thread {
                repeat(100) { repo.add("m$n-$it") }
            }
        }
        // 无论断言是否通过都清理新增记录，避免测试失败时污染表
        val newIds = try {
            threads.forEach { it.start() }
            threads.forEach { it.join() }
            // 自增 id 单调递增，并发期间新增记录的 id 必然大于 beforeMaxId
            repo.all().filter { it.id > beforeMaxId }.map { it.id }
        } finally {
            val inserted = repo.all().filter { it.id > beforeMaxId }.map { it.id }
            if (inserted.isNotEmpty()) cleanup(inserted)
        }
        assertEquals(800, newIds.size, "应新增 800 条")
        assertEquals(800, newIds.toSet().size, "id 必须唯一")
    }

    /** 按 id 删除本测试新增的记录，避免污染表 */
    private fun cleanup(ids: List<Long>) {
        transaction(db.exposedDatabase) {
            Messages.deleteWhere { Messages.id inList ids }
        }
    }
}
