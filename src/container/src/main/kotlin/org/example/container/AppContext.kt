package org.example.container

import org.example.container.annotation.Component
import org.example.container.annotation.Controller
import org.example.container.annotation.Repository
import org.example.container.annotation.Service
import java.nio.file.Files
import java.nio.file.Path
import kotlin.jvm.internal.DefaultConstructorMarker

/**
 * 容器认可的管理注解集合：@Component/@Repository/@Service/@Controller。
 * 被这些注解标记的类才会被 [scan] 收录并纳入容器管理。
 * 使用 Java 反射读取注解（`Class::class.java`），因此无需引入 kotlin-reflect。
 */
private val MANAGED_ANNOTATIONS = listOf(
    Component::class.java, Repository::class.java, Service::class.java, Controller::class.java,
)

/**
 * 轻量注解扫描 + 构造器注入容器（IoC 容器）。
 *
 * 职责：
 * - 扫描指定包及其子包，收集被 @Component/@Repository/@Service/@Controller 标注的类；
 * - 按类型解析实例，通过「构造器注入」自动装配依赖；
 * - 以单例方式缓存并复用已创建的实例。
 *
 * 典型用法：
 * ```
 * val context = AppContext()
 *     .provide(database)                    // 手动注册外部实例
 *     .provideValue(Int::class.java, 8080)  // 注册基本类型配置值
 *     .scan("org.example")                  // 扫描包下的注解类
 *     .get(MessageController::class.java)   // 取用实例
 * ```
 *
 * 注意事项：
 * - 纯 Java 反射实现（java.lang.reflect），不依赖 kotlin-reflect；
 * - 构造器参数必须是容器可解析的类型：已注册实例（[provide]/[provideValue]）或已收录的 bean；
 *   基本类型值需用 [provideValue] 显式提供；
 * - 同一类型返回单例；创建过程中会检测并拒绝循环依赖；
 * - 仅扫描 file 协议的资源目录，不扫描 jar 包内部的类；
 * - 容器未做并发保护，建议在单线程的初始化阶段完成装配。
 */
class AppContext {

    /** 实例缓存：类型 -> 单例实例（含 provide/provideValue 注册值与已装配的 bean） */
    private val instances = mutableMapOf<Class<*>, Any>()
    /** 被 [scan] 收录的 bean 类型集合，是 [get] 可装配范围的白名单 */
    private val beans = mutableSetOf<Class<*>>()
    /** 正在创建中的类型列表，用于循环依赖检测 */
    private val creating = mutableListOf<Class<*>>()

    /**
     * 手动注册一个外部实例（如 DatabaseManager、第三方 SDK 对象），按其实例类型放入容器。
     *
     * 典型使用：把无法通过构造器自动创建的对象（如需要显式连接数据库/读取配置的组件）
     * 预先注入容器，供后续 [get] 装配时作为构造器参数解析。
     *
     * @param instance 需要被容器管理的实例；非空，按运行时类型（javaClass）作为查找键
     * @return 返回 this，便于链式调用：provide(...).scan(...).get(...)
     * @see provideValue
     */
    fun provide(instance: Any): AppContext {
        instances[instance.javaClass] = instance
        return this
    }

    /**
     * 手动注册一个基本类型值（如 Int、Boolean、String 配置），按指定类型放入容器。
     *
     * 与 [provide] 的区别：本方法可显式指定注册类型，
     * 适用于构造器参数为基本类型（容器无法自动创建）或需要按超类型注入的场景。
     *
     * @param clazz 值的类型，作为容器查找的键
     * @param value 要注入的值
     * @return 返回 this，便于链式调用
     * @see provide
     */
    fun <T : Any> provideValue(clazz: Class<T>, value: T): AppContext {
        instances[clazz] = value
        return this
    }

    /**
     * 扫描指定包及其子包下的类，收集被 @Component/@Repository/@Service/@Controller 标注的类。
     *
     * 前提条件：classpath 中对应包目录必须是本地文件目录（file 协议），
     * 实现不扫描 jar 包内部的类。
     *
     * @param basePackage 基础包名，如 "org.example"；内部以 '.' 分隔
     * @return 返回 this，便于链式调用
     * @throws java.io.IOException 当无法读取包目录下的类文件时
     */
    fun scan(basePackage: String): AppContext {
        beans += scanClasses(basePackage).filter { isManaged(it) }
        return this
    }

    /**
     * 按类型获取 bean 实例；若尚未创建，则递归解析其构造器依赖并自动装配，随后缓存为单例。
     *
     * 解析规则：
     * 1. 实例已存在（[provide]/[provideValue] 注册或此前 [get] 创建）时直接返回；
     * 2. 否则要求该类型已被 [scan] 收录，并以「参数最多的真实构造器」递归创建；
     * 3. 创建过程维护「正在创建」类型列表，用于检测循环依赖。
     *
     * 副作用：首次调用会修改容器内部状态，将新实例写入实例缓存。
     *
     * @param clazz 目标类型
     * @return 该类型对应的单例实例
     * @throws IllegalArgumentException 当类型未被 [scan] 收录，或检测到循环依赖时
     * @throws IllegalStateException 当类型没有任何可装配的真实构造器时
     */
    fun <T : Any> get(clazz: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        instances[clazz]?.let { return it as T }
        require(clazz in beans) { "容器中没有可装配的 bean: $clazz" }
        require(clazz !in creating) { "检测到循环依赖: ${creating + clazz}" }
        creating += clazz
        val instance = try {
            create(clazz)
        } finally {
            creating.remove(clazz)
        }
        instances[clazz] = instance
        return instance
    }

    /**
     * 返回所有被 [Controller] 标注的 bean 实例，逐个自动装配并缓存为单例。
     *
     * 用于启动时批量注册路由：使用方拿到实例列表后交给 WebServer 批量注册，
     * 新增 controller 无需在启动代码里逐个 get + register。按类名排序，注册顺序稳定。
     *
     * @return 所有 controller 实例列表
     */
    fun controllers(): List<Any> =
        beans.filter { it.getAnnotation(Controller::class.java) != null }
            .sortedBy { it.name }
            .map { get(it) }

    /** 判断类是否带有任一管理注解（@Component/@Repository/@Service/@Controller） */
    private fun isManaged(clazz: Class<*>): Boolean =
        MANAGED_ANNOTATIONS.any { clazz.getAnnotation(it) != null }

    /**
     * 用「参数最多的真实构造器」实例化目标类，逐个解析构造器参数并注入。
     * 通过过滤 [kotlin.jvm.internal.DefaultConstructorMarker] 排除 Kotlin 默认参数的合成构造器。
     *
     * 注意：本方法不缓存实例，缓存由调用方 [get] 负责。
     *
     * @param clazz 要创建实例的目标类
     * @return 创建好的实例
     * @throws IllegalStateException 当类没有任何真实构造器，或构造器参数无法解析时
     */
    private fun <T : Any> create(clazz: Class<T>): T {
        val constructor = clazz.declaredConstructors
            .filter { it.parameterTypes.none { p -> p == DefaultConstructorMarker::class.java } }
            .maxByOrNull { it.parameterCount }
            ?: error("${clazz.simpleName} 无构造器，无法自动装配")
        constructor.isAccessible = true
        val args = constructor.parameterTypes.map { resolveInstance(it) }
        @Suppress("UNCHECKED_CAST")
        return constructor.newInstance(*args.toTypedArray()) as T
    }

    /**
     * 解析单个构造器参数类型，返回可注入的参数值。
     *
     * 解析顺序：
     * 1. 容器已注册实例（[provide]/[provideValue]/此前已装配的 bean）直接返回；
     * 2. 基本类型若无注册值则报错（容器无法凭空创建基本类型值）；
     * 3. 否则若该类型是已收录的 bean，则递归调用 [get] 装配并返回；
     * 4. 其余情况视为未注册，报错。
     *
     * @param java 构造器参数的类型
     * @return 可注入的参数值
     * @throws IllegalStateException 当参数类型无法从容器中解析时
     */
    private fun resolveInstance(java: Class<*>): Any? {
        instances[java]?.let { return it }
        if (java.isPrimitive) {
            error("构造器参数 $java 没有可注入的值，请用 provideValue 提供")
        }
        if (java in beans) {
            @Suppress("UNCHECKED_CAST")
            return get(java as Class<Any>)
        }
        error("构造器参数 $java 未在容器中注册")
    }
}

/**
 * 扫描 classpath 中指定包目录下的所有 .class 文件并加载为 [Class]，排除内部类（类名含 '$'）。
 * 仅处理 file 协议的资源目录（开发环境目录），不扫描 jar 包。
 * 无法加载的类会被静默忽略，不阻断整体扫描。
 *
 * @param basePackage 基础包名，如 "org.example"
 * @return 扫描并加载成功的类列表
 * @throws java.io.IOException 当无法读取包目录时
 */
private fun scanClasses(basePackage: String): List<Class<*>> {
    val classLoader = Thread.currentThread().contextClassLoader
    val path = basePackage.replace('.', '/')
    val classes = mutableListOf<Class<*>>()
    classLoader.getResources(path).toList().forEach { url ->
        if (url.protocol == "file") {
            val root = Path.of(url.toURI())
            Files.walk(root).use { stream ->
                stream.filter { it.toString().endsWith(".class") }.forEach { file ->
                    val relative = root.relativize(file).toString().removeSuffix(".class").replace('/', '.')
                    val className = "$basePackage.$relative"
                    if ('$' in className) return@forEach // 跳过内部类
                    try {
                        classes += Class.forName(className, false, classLoader)
                    } catch (_: Throwable) {
                        // 忽略无法加载的类
                    }
                }
            }
        }
    }
    return classes
}
