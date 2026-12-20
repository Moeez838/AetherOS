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

rootProject.name = "AetherOS"

include(
    ":app",
    ":core:common",
    ":core:model",
    ":core:security",
    ":core:network",
    ":core:data",
    ":ai:engine",
    ":service:runtime",
    ":feature:shell",
    ":feature:research",
    ":feature:media",
    ":feature:automation",
    ":feature:files",
    ":feature:notifications"
)
