plugins {
    kotlin("jvm")
}

dependencies {
    // WebServer 公共构造参数暴露了 Logger 类型，因此对使用方也应是 api 依赖
    api(project(":logger"))
    // @Controller 标注了 container 的 @Component 元注解，使用方解析注解元数据需要 container 在 classpath
    api(project(":container"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(17)
}
