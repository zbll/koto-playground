plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}
rootProject.name = "learn-kotlin"
include("app")
include("logger")
include("http-server")
include("database")
include("container")
include("redis")
