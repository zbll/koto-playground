package org.example.container

import org.example.container.annotation.Component
import org.example.container.annotation.Controller
import org.example.container.annotation.Repository
import org.example.container.annotation.Service
import java.nio.file.Files
import java.nio.file.Path
import kotlin.jvm.internal.DefaultConstructorMarker

/** 可被容器管理的注解（Java 反射读取，无需 kotlin-reflect） */
private val MANAGED_ANNOTATIONS = listOf(
    Component::class.java, Repository::class.java, Service::class.java, Controller::class.java,
)

/**
 * 轻量注解扫描 + 构造器注入容器。
 * 用法：AppContext().provide(database).scan("org.example").get(MessageController::class)
 * 纯 Java 反射实现；构造器参数须可解析（引用类型 bean 或 provideValue 提供的基本类型值）。
 */
class AppContext {

    private val instances = mutableMapOf<Class<*>, Any>()
    private val beans = mutableSetOf<Class<*>>()
    private val creating = mutableListOf<Class<*>>()

    /** 手动提供外部实例（如 DatabaseManager），按实例类型入容器 */
    fun provide(instance: Any): AppContext {
        instances[instance.javaClass] = instance
        return this
    }

    /** 提供基本类型值（如 Int 配置），按类型入容器 */
    fun <T : Any> provideValue(clazz: Class<T>, value: T): AppContext {
        instances[clazz] = value
        return this
    }

    /** 扫描指定包及其子包下的注解类（@Component/@Repository/@Service/@Controller） */
    fun scan(basePackage: String): AppContext {
        beans += scanClasses(basePackage).filter { isManaged(it) }
        return this
    }

    /** 按类型获取实例：递归解析构造器参数并自动创建依赖；同一类型返回单例 */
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

    /** 是否被管理注解标记 */
    private fun isManaged(clazz: Class<*>): Boolean =
        MANAGED_ANNOTATIONS.any { clazz.getAnnotation(it) != null }

    /** 用参数最多的真实构造器实例化：逐个解析参数并注入（排除 Kotlin 默认参数的合成构造器） */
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

    /** 解析参数类型：优先容器（provide/provideValue/已装配 bean），否则递归装配 bean，否则报错 */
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

/** 扫描包目录下所有 .class 并加载，排除内部类 */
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
