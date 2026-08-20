package org.example.database

import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals

/** 从 database 模块配置读取本地连接参数（koto_playground 库） */
class DatabaseManagerTest {

    private val config = DatabaseConfig.load()

    @Test
    fun `JDBC 路径连接本地库并执行查询`() {
        DatabaseManager(config).use { db ->
            val one = db.connection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SELECT 1").use { rs ->
                        rs.next()
                        rs.getInt(1)
                    }
                }
            }
            assertEquals(1, one)
        }
    }

    @Test
    fun `Exposed 事务路径连接本地库并执行查询`() {
        DatabaseManager(config).use { db ->
            val one = transaction(db.exposedDatabase) {
                exec("SELECT 1") { rs -> rs.next(); rs.getInt(1) }
            }
            assertEquals(1, one)
        }
    }

    @Test
    fun `load 指定名字读取对应配置文件`() {
        val config = DatabaseConfig.load("test")
        assertEquals("jdbc:mysql://test-db:3306/testdb?useSSL=false", config.url)
        assertEquals("testuser", config.user)
        assertEquals("testpass", config.password)
    }
}
