pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        if (System.getenv("CI") == "true") {
            maven {
                name = "MavenCentralGoogleMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            }
            mavenCentral()
        } else {
            mavenCentral()
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (System.getenv("CI") == "true") {
            maven {
                name = "MavenCentralGoogleMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            }
            mavenCentral()
        } else {
            mavenCentral()
        }
    }
}

rootProject.name = "Project Waifu"
include(":app", ":core")
