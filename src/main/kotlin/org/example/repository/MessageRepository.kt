package org.example.repository

import org.example.model.Message
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * 数据层：内存留言存储。
 * CopyOnWriteArrayList + AtomicLong 保证并发安全：
 * HttpServer 默认用多线程处理请求，读写可能同时发生。
 */
class MessageRepository {

    private val messages = CopyOnWriteArrayList<Message>()
    private val idGen = AtomicLong(1)

    /** 新增一条留言，返回带自增 id 的记录 */
    fun add(text: String): Message {
        val message = Message(idGen.getAndIncrement(), text)
        messages += message
        return message
    }

    /** 按加入顺序返回全部留言 */
    fun all(): List<Message> = messages.toList()

    /** 留言总数 */
    fun count(): Int = messages.size
}
