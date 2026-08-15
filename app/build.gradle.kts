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
}

kotlin {
    jvmToolchain(17)
}
