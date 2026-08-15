package org.example.model

import org.example.web.annotation.RequestField

/** 登录请求入参：username、password 均必填 */
data class LoginRequest(
    @RequestField("username", required = true) val username: String?,
    @RequestField("password", required = true) val password: String?,
)
