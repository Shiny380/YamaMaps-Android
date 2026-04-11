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
        google()
        mavenCentral()
    }
}

//includeBuild("/home/dan/Projects/map/ramani-maps/ramani-maplibre") {
//    dependencySubstitution {
//        substitute(module("org.ramani-maps:ramani-maplibre"))
//            .using(project(":"))
//    }
//}

rootProject.name = "MapApp"
include(":app")