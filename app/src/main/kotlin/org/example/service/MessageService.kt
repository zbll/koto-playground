package org.example.service

import org.example.container.annotation.Service
import org.example.model.Message
import org.example.repository.MessageRepository

/**
 * 业务层：留言业务规则。校验不通过抛 IllegalArgumentException，由表现层转 HTTP 状态码。
 */
@Service
class MessageService(
    private val repository: MessageRepository,
    private val maxMessageLength: Int = MAX_MESSAGE_LENGTH,
) {

    /** 消息默认最大长度，可由配置文件覆盖 */
    companion object {
        const val MAX_MESSAGE_LENGTH = 500
    }

    fun listMessages(): List<Message> = repository.all()

    fun count(): Int = repository.count()

    /** 新增留言：去除首尾空白后校验非空、长度不超限，再落库 */
    fun addMessage(text: String): Message {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "消息不能为空" }
        require(trimmed.length <= maxMessageLength) { "消息过长，最多 $maxMessageLength 字符" }
        return repository.add(trimmed)
    }
}
