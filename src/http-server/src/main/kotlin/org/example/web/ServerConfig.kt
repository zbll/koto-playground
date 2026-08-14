package org.example.web

import java.util.Properties

/**
 * http-server 模块配置，从 classpath 的 http-server.properties 读取。
 *
 * 职责：集中管理服务器的端口、线程数、日志截断长度以及各层请求体大小上限，
 * 供 [WebServer] 与 [org.example.web.binder.RequestBinder] 使用。
 *
 * 使用场景：一般无需手动构造，通过 [load] 读取配置文件；缺省项自动回退到内置默认值。
 * 配置项与 properties 键名的对应关系见 [load]。
 *
 * 注意：
 * - 各大小上限单位为字节，用于防 DoS，需保证整体上限能容纳最大文件与字段；
 * - 本类是不可变数据类，线程安全。
 *
 * @param port 监听端口，对应属性 server.port
 * @param maxLogBodyLength 请求日志中请求体/响应体的截断长度，对应属性 log.max-body-length
 * @param threads 线程池线程数，对应属性 server.threads
 * @param maxRequestBytes 整体请求读取硬上限（字节），防 DoS，需能容纳文件与字段
 * @param maxBodyBytes 请求体非文件部分大小上限（字节），含文件的请求剔除文件大小后判定
 * @param maxFileSize 单个上传文件大小上限（字节），每个文件单独判定
 */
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

        /**
         * 读取模块配置，缺省回退到内置默认。
         *
         * 从 classpath 根目录的 /http-server.properties 读取；文件不存在或某个键缺失时，
         * 对应字段使用内置默认值（见各 DEFAULT_* 常量与 8080/500/4 等缺省值）。
         *
         * @return 组装好的 [ServerConfig] 实例
         */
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
