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
}

tasks.register<Delete>("clean") {
    delete(layout.buildDirectory.asFile)
}