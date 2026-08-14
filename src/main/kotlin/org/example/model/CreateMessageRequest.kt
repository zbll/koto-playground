package org.example.model

import org.example.web.annotation.RequestField

/** 创建留言的请求入参：text 对应请求中 JSON / 表单的 message 字段，必填 */
data class CreateMessageRequest(
    @RequestField("message", required = true) val text: String?,
)
