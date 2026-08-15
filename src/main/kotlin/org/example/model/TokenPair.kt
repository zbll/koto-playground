package org.example.model

/** 登录/刷新返回的 token 对 */
data class TokenPair(val accessToken: String, val refreshToken: String)
