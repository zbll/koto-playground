package org.example.web.binder

/**
 * multipart/form-data 上传的文件：原始字节内容与元数据。
 *
 * 职责：作为文件 part 的绑定结果，携带文件名、Content-Type 与原始字节，
 * 供 controller 保存到磁盘、上传远端等。
 *
 * 使用场景：请求 DTO 中标注 [org.example.web.annotation.RequestField] 的字段
 * 对应 multipart 文件 part 时，绑定为该类型。
 *
 * 注意：
 * - [bytes] 为内存中的原始字节，超大文件会占用较多堆内存，读取时受大小上限约束；
 * - 文件名与 Content-Type 缺失时分别为空串。
 *
 * @param filename 上传文件名（Content-Disposition 的 filename 字段），缺失为空串
 * @param contentType part 的 Content-Type 头，缺失为空串
 * @param bytes 文件原始字节内容
 */
data class UploadedFile(
    val filename: String,
    val contentType: String,
    val bytes: ByteArray,
)
