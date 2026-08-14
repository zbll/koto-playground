package org.example.repository

import org.example.container.annotation.Repository
import org.example.database.DatabaseManager
import org.example.model.Message
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

/**
 * 数据层：留言存储，基于 Exposed DSL 读写 messages 表。
 * 每个方法独立事务，返回 Message 模型。
 */
@Repository
class MessageRepository(private val db: DatabaseManager) {

    /** 新增一条留言，返回带自增 id 的记录 */
    fun add(text: String): Message = transaction(db.exposedDatabase) {
        val id = Messages.insert { it[Messages.text] = text } get Messages.id
        Message(id, text)
    }

    /** 按 id 顺序返回全部留言 */
    fun all(): List<Message> = transaction(db.exposedDatabase) {
        Messages.selectAll()
            .orderBy(Messages.id)
            .map { Message(it[Messages.id], it[Messages.text]) }
    }

    /** 留言总数 */
    fun count(): Int = transaction(db.exposedDatabase) {
        Messages.selectAll().count().toInt()
    }
}
