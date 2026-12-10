buildscript {
    repositories {
        google()
        mavenCentral()
    }

    dependencies {
        classpath(libs.commons.configuration)
    }
}

plugins {
    alias(commonsLibs.plugins.android) apply false
    alias(commonsLibs.plugins.parcelize) apply false
    alias(commonsLibs.plugins.kotlinSerialization) apply false
    alias(commonsLibs.plugins.ksp) apply false
    alias(libs.plugins.firebase.testlab) apply false
    alias(libs.plugins.roborazzi) apply false
    // Modules shared/ (Kotlin Multiplatform) and desktop/ (Compose Desktop): Kotlin and AGP follow
    // commonsLibs, which does not declare these plugins.
    id("org.jetbrains.kotlin.multiplatform") version
        commonsLibs.versions.kotlin.asProvider().get() apply false
    id("org.jetbrains.kotlin.jvm") version
        commonsLibs.versions.kotlin.asProvider().get() apply false
    id("com.android.kotlin.multiplatform.library") version
        commonsLibs.versions.gradlePlugins.agp.get() apply false
    alias(commonsLibs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.ktfmt) apply false
}

tasks.register<Delete>("clean") {
    delete(layout.buildDirectory.asFile)
}