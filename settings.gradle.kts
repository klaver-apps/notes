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
        // Versions partagées avec Commons (SDK, AGP, Kotlin, KSP, Material, Biometric…) : une montée de
        // version dans ../commons s'applique à Notes sans modification.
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

// Version locale de Commons (../commons, branche klaver) : compilée depuis les sources
includeBuild("../commons") {
    dependencySubstitution { substitute(module("com.klaver:commons")).using(project(":commons")) }
}
