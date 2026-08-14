plugins {
    kotlin("jvm") version "2.0.20"
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.zaxxer:HikariCP:7.1.0")
    // 使用方要用 Exposed DSL 写业务表，因此 api 暴露
    api("org.jetbrains.exposed:exposed-core:0.56.0")
    api("org.jetbrains.exposed:exposed-jdbc:0.56.0")
    api("org.jetbrains.exposed:exposed-java-time:0.56.0")
    implementation("com.mysql:mysql-connector-j:9.7.0")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.16")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(17)
}
