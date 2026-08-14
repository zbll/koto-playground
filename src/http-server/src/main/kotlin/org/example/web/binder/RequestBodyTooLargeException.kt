package org.example.web.binder

/** 请求体（非文件部分）或单个文件超过大小上限：Router 捕获后转 413 */
class RequestBodyTooLargeException(message: String) : RuntimeException(message)
