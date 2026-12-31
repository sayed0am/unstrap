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

rootProject.name = "OpenStrap"
include(":app", ":core", ":protocol", ":straps:heartrate", ":straps:testing", ":straps:pretend-helio",
    ":baselineprofile", ":iphone", ":bluetooth-test", ":detekt-rules")
