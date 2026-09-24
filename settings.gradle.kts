import java.util.Properties

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        maven(url = "https://jitpack.io")
    }
}

val localProperties = Properties().apply {
    val localPropertiesFile = file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use(::load)
    }
}
val localRamaniMaplibrePath = providers.gradleProperty("localRamaniMaplibrePath").orNull
    ?: localProperties.getProperty("localRamaniMaplibrePath")

if (!localRamaniMaplibrePath.isNullOrBlank() && file(localRamaniMaplibrePath).exists()) {
    includeBuild(localRamaniMaplibrePath) {
        dependencySubstitution {
            substitute(module("org.ramani-maps:ramani-maplibre"))
                .using(project(":"))
        }
    }
}

rootProject.name = "Yama"
include(":app")
