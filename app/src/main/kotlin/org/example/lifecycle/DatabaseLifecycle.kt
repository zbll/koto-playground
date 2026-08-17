package org.example.lifecycle

import org.example.database.DatabaseManager
import org.example.logger.Logger
import org.example.repository.Messages
import org.example.repository.Users
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

/**
 * 数据库生命周期：启动时验证连接并建表，关闭时释放连接池。
 * 连接失败仅告警不阻塞启动。
 */
class DatabaseLifecycle(
    private val database: DatabaseManager,
    private val logger: Logger,
) : Lifecycle {

    override fun start() {
        try {
            database.connection().use { logger.info { "数据库连接成功" } }
            transaction(database.exposedDatabase) { SchemaUtils.create(Messages, Users) }
        } catch (e: Exception) {
            logger.error { "数据库连接失败：${e.message}" }
        }
    }

    override fun stop() = database.close()
}
