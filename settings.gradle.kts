pluginManagement {
    repositories {
        exclusiveContent {
            forRepository {
                maven {
                    name = "GoogleMaven"
                    url = uri("https://dl.google.com/dl/android/maven2/")
                }
            }
            filter {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        exclusiveContent {
            forRepository {
                maven {
                    name = "MavenCentral"
                    url = uri("https://repo.maven.apache.org/maven2/")
                }
            }
            filter { includeGroupByRegex(".*") }
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository {
                maven {
                    name = "GoogleMaven"
                    url = uri("https://dl.google.com/dl/android/maven2/")
                }
            }
            filter {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        exclusiveContent {
            forRepository {
                maven {
                    name = "MavenCentral"
                    url = uri("https://repo.maven.apache.org/maven2/")
                }
            }
            filter { includeGroupByRegex("io\\.github\\.libxposed.*") }
        }
    }
}

rootProject.name = "RcsUnblock"
include(":app")
