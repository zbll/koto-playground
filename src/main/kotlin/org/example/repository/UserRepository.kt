package org.example.repository

import org.example.container.annotation.Repository
import org.example.database.DatabaseManager
import org.example.model.User
import org.jetbrains.exposed.exceptions.ExposedSQLException
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.sql.SQLException

/**
 * 数据层：用户存储，基于 Exposed DSL 读写 users 表。
 * 每个方法独立事务，返回 User 模型。
 */
@Repository
class UserRepository(private val db: DatabaseManager) {

    /** 新增用户，返回带自增 id 的记录；并发下用户名重复由唯一索引兜底并转业务异常 */
    fun create(username: String, passwordHash: String): User = try {
        transaction(db.exposedDatabase) {
            val id = Users.insert {
                it[Users.username] = username
                it[Users.passwordHash] = passwordHash
            } get Users.id
            User(id, username, passwordHash)
        }
    } catch (e: ExposedSQLException) {
        // SQLState 23000 = 完整性约束违反；users 表唯一约束即 username，转为业务可理解的异常
        if ((e.cause as? SQLException)?.sqlState == "23000") {
            throw IllegalArgumentException("用户名已存在")
        }
        throw e
    }

    /** 按用户名查询，不存在返回 null */
    fun findByUsername(username: String): User? = transaction(db.exposedDatabase) {
        Users.selectAll()
            .where { Users.username eq username }
            .map { User(it[Users.id], it[Users.username], it[Users.passwordHash]) }
            .firstOrNull()
    }

    /** 按 id 查询，不存在返回 null */
    fun findById(id: Long): User? = transaction(db.exposedDatabase) {
        Users.selectAll()
            .where { Users.id eq id }
            .map { User(it[Users.id], it[Users.username], it[Users.passwordHash]) }
            .firstOrNull()
    }
}
