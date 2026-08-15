package org.example.web.binder

/**
 * 请求体（非文件部分）或单个文件超过大小上限：Router 捕获后转 413。
 *
 * 触发场景：请求体非文件部分超过 ServerConfig.maxBodyBytes，或 multipart 的
 * 单个文件超过 maxFileSize。
 *
 * @param message 超限说明
 */
class RequestBodyTooLargeException(message: String) : RuntimeException(message)
