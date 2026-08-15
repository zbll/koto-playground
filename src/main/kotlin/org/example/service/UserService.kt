package org.example.service

import org.example.container.annotation.Service
import org.example.model.User
import org.example.repository.UserRepository
import org.example.security.PasswordHasher

/**
 * 业务层：用户注册与登录。校验失败抛 IllegalArgumentException，由表现层转 HTTP 状态码。
 */
@Service
class UserService(private val userRepository: UserRepository) {

    /** 注册：用户名非空且唯一、密码至少 6 位；密码用 PBKDF2 哈希后落库 */
    fun register(username: String, password: String): User {
        val trimmed = username.trim()
        require(trimmed.isNotEmpty()) { "用户名不能为空" }
        require(trimmed.length <= 64) { "用户名过长" }
        require(password.length >= 6) { "密码至少 6 位" }
        require(userRepository.findByUsername(trimmed) == null) { "用户名已存在" }
        return userRepository.create(trimmed, PasswordHasher.hash(password))
    }

    /** 登录：用户名与密码任一不匹配都返回统一错误，避免泄露用户名是否存在 */
    fun login(username: String, password: String): User {
        val user = userRepository.findByUsername(username.trim())
            ?: throw IllegalArgumentException("用户名或密码错误")
        require(PasswordHasher.verify(password, user.passwordHash)) { "用户名或密码错误" }
        return user
    }

    /** 按 id 查询用户，不存在返回 null */
    fun findById(id: Long): User? = userRepository.findById(id)
}
