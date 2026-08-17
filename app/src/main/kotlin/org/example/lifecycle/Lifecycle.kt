package org.example.lifecycle

/**
 * 应用生命周期接口：管理应用启动/关闭时需初始化和释放的资源。
 *
 * 约定：
 * - [start] 在应用启动时按注册顺序调用（网络服务启动前）；
 * - [stop] 在应用关闭时按注册逆序调用（网络服务停止后），与 [start] 成对。
 */
interface Lifecycle {

    /** 初始化/启动资源；按注册顺序调用 */
    fun start() {}

    /** 释放资源；按注册逆序调用 */
    fun stop() {}
}
