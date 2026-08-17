plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":logger"))
    implementation("redis.clients:jedis:5.1.0")
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(17)
}
