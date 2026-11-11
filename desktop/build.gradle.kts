@file:OptIn(ExperimentalRoborazziApi::class)

import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// App Linux (Compose Desktop). Options de lancement : voir LaunchOptions.kt et CLAUDE.md (« Desktop
// »).
plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(commonsLibs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.ktfmt)
}

val javaTarget = commonsLibs.versions.app.build.kotlinJVMTarget.get()

kotlin { compilerOptions { jvmTarget.set(JvmTarget.fromTarget(javaTarget)) } }

java {
    sourceCompatibility = JavaVersion.toVersion(javaTarget)
    targetCompatibility = JavaVersion.toVersion(javaTarget)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)

    testImplementation(libs.junit)
    testImplementation(libs.compose.desktop.ui.test.junit4)
    testImplementation(libs.roborazzi.compose.desktop)
}

val mainClassName = "com.klaver.notes.desktop.MainKt"

compose.desktop { application { mainClass = mainClassName } }

roborazzi {
    // Images de référence des tests d'interface (rendu hors écran), comme android/src/screenshots
    outputDir.set(file("src/screenshots"))
    compare { outputDir.set(file("build/outputs/screenshots_comparison")) }
}

tasks.test {
    // Les tests ne doivent jamais toucher au vrai dossier de données de l'utilisateur
    val testDataDir = layout.buildDirectory.dir("tmp/test-data")
    environment("NOTES_DATA_DIR", testDataDir.get().asFile.absolutePath)
    doFirst { testDataDir.get().asFile.mkdirs() }
}

// Lance la vraie fenêtre, enregistre une capture PNG de son contenu (rendu de l'app elle-même, pas
// une capture d'écran) dans desktop/build/captures/window.png, puis ferme l'app. Dossier de données
// temporaire dans build/. Paramètres : -Pcapture.file=<png>, -Pcapture.delay=<ms>,
// -Pcapture.devices (écran des appareils).
tasks.register<JavaExec>("captureWindow") {
    group = "verification"
    description = "Ouvre l'app, capture le contenu de sa fenêtre en PNG, puis la ferme."
    val runtime = sourceSets.main.get().runtimeClasspath
    classpath = runtime
    mainClass.set(mainClassName)
    val captureFile =
        providers
            .gradleProperty("capture.file")
            .map { file(it).absolutePath }
            .orElse(
                layout.buildDirectory.file("captures/window.png").map { it.asFile.absolutePath }
            )
    val delay = providers.gradleProperty("capture.delay").orElse("1500")
    val dataDir = layout.buildDirectory.dir("tmp/capture-data")
    val devicesScreen = providers.gradleProperty("capture.devices")
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "--data-dir",
                dataDir.get().asFile.absolutePath,
                "--capture",
                captureFile.get(),
                "--capture-delay",
                delay.get(),
            ) +
                // La capture n'annonce rien sur le réseau ; avec -Pcapture.devices, l'écran des
                // appareils, sur un port choisi par le système
                if (devicesScreen.isPresent) {
                    listOf("--devices", "--sync-port", "0", "--no-discovery")
                } else {
                    listOf("--no-sync")
                }
        }
    )
    outputs.upToDateWhen { false }
}

// Script de lancement direct (sans Gradle entre l'app et le shell) :
// desktop/build/launcher/notes-desktop
// [options]. Utile au mode sans fenêtre, que l'on arrête par SIGTERM (kill) ou Ctrl+C.
tasks.register("launcher") {
    group = "application"
    description = "Écrit build/launcher/notes-desktop, qui lance l'app avec la JVM de Gradle."
    val runtime = sourceSets.main.get().runtimeClasspath
    val javaHome = providers.systemProperty("java.home")
    val script = layout.buildDirectory.file("launcher/notes-desktop")
    inputs.files(runtime)
    inputs.property("javaHome", javaHome)
    outputs.file(script)
    doLast {
        val file = script.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |#!/bin/sh
            |exec '${javaHome.get()}/bin/java' -cp '${runtime.asPath}' $mainClassName "${'$'}@"
            |"""
                .trimMargin()
        )
        file.setExecutable(true)
    }
}

ktfmt { kotlinLangStyle() }

// Utilisée par le hook .scripts/pre-commit (chemins relatifs à ce module)
tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(projectDir)
    include("**/*.kt")
    exclude("build/**")
}
