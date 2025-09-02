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
        // maven(url = "https://jitpack.io") // only if you add JitPack deps later
    }
}
rootProject.name = "PTZ_controller"
include(":app")
