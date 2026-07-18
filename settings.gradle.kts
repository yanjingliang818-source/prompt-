pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "GemoraNative"

include(":app")
include(":core:model", ":core:parser", ":core:data", ":core:network", ":core:design")
include(":feature:matrix", ":feature:chat", ":feature:editor", ":feature:settings")
include(":migration-bridge")

project(":core:model").projectDir = file("core/model")
project(":core:parser").projectDir = file("core/parser")
project(":core:data").projectDir = file("core/data")
project(":core:network").projectDir = file("core/network")
project(":core:design").projectDir = file("core/design")
project(":feature:matrix").projectDir = file("feature/matrix")
project(":feature:chat").projectDir = file("feature/chat")
project(":feature:editor").projectDir = file("feature/editor")
project(":feature:settings").projectDir = file("feature/settings")
