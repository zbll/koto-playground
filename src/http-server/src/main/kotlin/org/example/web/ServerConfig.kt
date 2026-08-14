package org.example.web

import java.util.Properties

/** http-server 模块配置，从 classpath 的 http-server.properties 读取 */
data class ServerConfig(
    val port: Int,
    val maxLogBodyLength: Int,
    val threads: Int,
) {
    companion object {
        /** 读取模块配置，缺省回退到内置默认 */
        fun load(): ServerConfig {
            val props = Properties().apply {
                ServerConfig::class.java.getResourceAsStream("/http-server.properties")?.use { load(it) }
            }
            return ServerConfig(
                port = props.getProperty("server.port", "8080").toInt(),
                maxLogBodyLength = props.getProperty("log.max-body-length", "500").toInt(),
                threads = props.getProperty("server.threads", "4").toInt(),
            )
        }
    }
}
