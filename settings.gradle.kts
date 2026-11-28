pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "simple-audiobook-player"

include(
    ":composeApp",
    ":core:model",
    ":core:database",
    ":core:playback",
    ":core:library",
    ":core:sync",
    ":sync-file",
    ":sync-server-client",
)
