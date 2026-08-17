plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":http-server"))
    implementation(project(":logger"))
    implementation(project(":database"))
    implementation(project(":container"))
    implementation(project(":redis"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("org.example.MainKt")
    // 运行时 JVM 日志：GC 输出到独立文件，OOM 时自动堆转储
    applicationDefaultJvmArgs = listOf(
        "-Xlog:gc*:file=logs/gc-%t.log:time,uptime,level,tags",
        "-XX:+HeapDumpOnOutOfMemoryError",
        "-XX:HeapDumpPath=logs/",
    )
}

kotlin {
    jvmToolchain(17)
}
