package org.example.web.binder

/** multipart/form-data 上传的文件：原始字节内容与元数据 */
data class UploadedFile(
    val filename: String,
    val contentType: String,
    val bytes: ByteArray,
)
