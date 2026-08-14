plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}
rootProject.name = "learn-kotlin"
include("src:logger")
findProject(":src:logger")?.name = "logger"
include("src:http-server")
findProject(":src:http-server")?.name = "http-server"
include("src:database")
findProject(":src:database")?.name = "database"
include("src:container")
findProject(":src:container")?.name = "container"
include("src:redis")
findProject(":src:redis")?.name = "redis"
