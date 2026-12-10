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
    versionCatalogs {
        // Versions shared with Commons (SDK, AGP, Kotlin, KSP, Material, Biometric…): a version
        // bump in ../commons applies to Notes without any change.
        create("commonsLibs") { from(files("../commons/gradle/libs.versions.toml")) }
    }
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://jitpack.io")
        }
    }
}

rootProject.name = "Notes"
include(":android", ":shared", ":desktop", ":scan-core")

// Local version of Commons (../commons, branch klaver): compiled from the sources
includeBuild("../commons") {
    dependencySubstitution { substitute(module("com.klaver:commons")).using(project(":commons")) }
}
