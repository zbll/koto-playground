package org.example.repository

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.javatime.timestamp

/** 留言表：id 自增主键、text 内容、created_at 创建时间 */
object Messages : Table("messages") {
    val id = long("id").autoIncrement()
    val text = varchar("text", 500)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}
