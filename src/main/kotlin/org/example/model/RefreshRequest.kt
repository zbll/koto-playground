package org.example.model

import org.example.web.annotation.RequestField

/** 刷新/注销请求入参：refreshToken 必填 */
data class RefreshRequest(
    @RequestField("refreshToken", required = true) val refreshToken: String?,
)
