package org.example.web

import java.util.Properties

/** http-server 模块配置，从 classpath 的 http-server.properties 读取 */
data class ServerConfig(
    val port: Int,
    val maxLogBodyLength: Int,
    val threads: Int,
    /** 整体请求读取硬上限（字节），防 DoS，需能容纳文件与字段 */
    val maxRequestBytes: Int,
    /** 请求体非文件部分大小上限（字节），含文件的请求剔除文件大小后判定 */
    val maxBodyBytes: Int,
    /** 单个上传文件大小上限（字节），每个文件单独判定 */
    val maxFileSize: Int,
) {
    companion object {
        /** 默认整体请求读取硬上限：1G，需能容纳最大文件与字段 */
        const val DEFAULT_MAX_REQUEST_BYTES = 1024 * 1024 * 1024
        /** 默认请求体（非文件部分）大小上限：5M */
        const val DEFAULT_MAX_BODY_BYTES = 5 * 1024 * 1024
        /** 默认单个文件大小上限：500M */
        const val DEFAULT_MAX_FILE_SIZE = 500 * 1024 * 1024

        /** 读取模块配置，缺省回退到内置默认 */
        fun load(): ServerConfig {
            val props = Properties().apply {
                ServerConfig::class.java.getResourceAsStream("/http-server.properties")?.use { load(it) }
            }
            return ServerConfig(
                port = props.getProperty("server.port", "8080").toInt(),
                maxLogBodyLength = props.getProperty("log.max-body-length", "500").toInt(),
                threads = props.getProperty("server.threads", "4").toInt(),
                maxRequestBytes = props.getProperty(
                    "server.max-request-bytes",
                    DEFAULT_MAX_REQUEST_BYTES.toString(),
                ).toInt(),
                maxBodyBytes = props.getProperty(
                    "server.max-body-bytes",
                    DEFAULT_MAX_BODY_BYTES.toString(),
                ).toInt(),
                maxFileSize = props.getProperty(
                    "server.max-file-size",
                    DEFAULT_MAX_FILE_SIZE.toString(),
                ).toInt(),
            )
        }
    }
}
