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

// Images published with the apps (README.md): Roborazzi references of the README tests, the
// computer ones framed into docs/readme (docs/agent/documentation-site.md)
tasks.register("updatePublishedScreenshots") {
    group = "documentation"
    description = "Enregistre les images du README (Android et PC) et met celles du PC dans leur cadre."
    dependsOn(
        ":android:recordRoborazziDebug",
        ":desktop:recordRoborazziJvm",
        ":desktop:frameReadmeScreenshots",
    )
}

tasks.register("checkPublishedScreenshots") {
    group = "verification"
    description = "Vérifie que les images du README sont celles que les apps dessinent."
    dependsOn(
        ":android:verifyRoborazziDebug",
        ":desktop:verifyRoborazziJvm",
        ":desktop:checkReadmeFrames",
    )
}
