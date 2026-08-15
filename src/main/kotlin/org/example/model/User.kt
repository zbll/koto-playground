package org.example.model

/** 用户实体：id、用户名、密码哈希 */
data class User(val id: Long, val username: String, val passwordHash: String)

/** 对外公开的用户信息（不含密码哈希），用于 /api/me 等响应 */
data class UserView(val id: Long, val username: String)
