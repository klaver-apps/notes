@file:OptIn(ExperimentalRoborazziApi::class)

import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.security.MessageDigest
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

// Ardoise (sous-étape 08) : le générateur est un jeu de sources à part, lancé avant la compilation
val ardoiseGenerator: SourceSet = sourceSets.create("ardoiseGenerator")

kotlin { compilerOptions { jvmTarget.set(JvmTarget.fromTarget(javaTarget)) } }

java {
    sourceCompatibility = JavaVersion.toVersion(javaTarget)
    targetCompatibility = JavaVersion.toVersion(javaTarget)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    // Ardoise (sous-étape 08)
    implementation(libs.compose.desktop.material3)
    implementation(libs.compose.components.resources)
    // Base de données chiffrée (sous-étape 06)
    implementation(libs.sqlite.jdbc.crypt)

    testImplementation(libs.junit)
    testImplementation(libs.compose.desktop.ui.test.junit4)
    testImplementation(libs.roborazzi.compose.desktop)
    testImplementation(libs.kotlinx.coroutines.test)
    // Ardoise (sous-étape 08) : le compilateur Compose, appliqué à tout le module, exige le runtime
    // Compose sur le classpath du générateur (qui ne s'en sert pas) ; tests du générateur
    "ardoiseGeneratorCompileOnly"(compose.runtime)
    testImplementation(ardoiseGenerator.output)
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
    // Schéma de la base (sous-étape 06) : -Pnotes.schema.record enregistre
    // desktop/schemas/<version>.sql
    if (providers.gradleProperty("notes.schema.record").isPresent) {
        systemProperty("notes.schema.record", "true")
    }
}

// Lance la vraie fenêtre, enregistre une capture PNG de son contenu (rendu de l'app elle-même, pas
// une capture d'écran) dans desktop/build/captures/window.png, puis ferme l'app. Dossier de données
// temporaire dans build/. Paramètres : -Pcapture.file=<png>, -Pcapture.delay=<ms>,
// -Pcapture.devices (écran des appareils), -Pcapture.sampleData (jeu d'essai),
// -Pcapture.theme=dark, -Pcapture.note=<identité> (une note dans l'éditeur).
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
    // Écran principal (sous-étape 09) : -Pcapture.sampleData remplit la base (vide) du jeu d'essai,
    // -Pcapture.theme=light|dark force le thème
    val sampleData = providers.gradleProperty("capture.sampleData")
    val theme = providers.gradleProperty("capture.theme")
    // Éditeur (sous-étape 10) : -Pcapture.note=<identité> ouvre cette note (avec le jeu d'essai :
    // 5a3b1e00000000000000000000000001 pour la première)
    val note = providers.gradleProperty("capture.note")
    // Réglages (sous-étape 14) : -Pcapture.settings ouvre les réglages
    val settingsScreen = providers.gradleProperty("capture.settings")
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
                (if (sampleData.isPresent) listOf("--sample-data") else emptyList()) +
                (if (theme.isPresent) listOf("--theme", theme.get()) else emptyList()) +
                (if (note.isPresent) listOf("--open-note", note.get()) else emptyList()) +
                (if (settingsScreen.isPresent) listOf("--settings") else emptyList()) +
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

// --- Ardoise en Compose (sous-étape 08) ---
// Le design system Ardoise est généré depuis les sources de ../commons (jamais recopié à la main) :
// couleurs, dimensions, typographie, courbes, icônes (Kotlin), chaînes de Notes et police
// (ressources Compose). Sortie dans build/generated/ardoise, refaite dès qu'une source change.
// Le générateur échoue sur toute ressource Ardoise qu'il ne sait pas traduire.
// Détails : app-linux-synchro/08-ardoise-compose.md.
val commonsModuleDir = rootProject.layout.projectDirectory.dir("../commons/commons")
val commonsResDir = commonsModuleDir.dir("src/main/res")
val notesResDir = rootProject.layout.projectDirectory.dir("android/src/main/res")
val ardoiseKotlinDir = layout.buildDirectory.dir("generated/ardoise/kotlin")
val ardoiseResourcesDir = layout.buildDirectory.dir("generated/ardoise/composeResources")
// Code et ressources où chercher les chaînes de Commons dont Notes se sert
val ardoiseScanDirs =
    listOf(
        rootProject.layout.projectDirectory.dir("android/src/main/java"),
        notesResDir,
        layout.projectDirectory.dir("src/main/kotlin"),
    )
val ardoisePackage = "com.klaver.notes.desktop.ardoise"
val resourcesPackage = "com.klaver.notes.desktop.resources"

val generateArdoise =
    tasks.register<JavaExec>("generateArdoise") {
        group = "build"
        description = "Génère Ardoise (tokens, icônes, chaînes, police) depuis ../commons et Notes."
        classpath = ardoiseGenerator.runtimeClasspath
        mainClass.set("com.klaver.notes.desktop.ardoise.generator.MainKt")
        inputs
            .files(
                fileTree(commonsResDir) {
                    include(
                        "values*/**",
                        "drawable*/ardoise_ic_*.xml",
                        "font/**",
                        "interpolator/**",
                    )
                }
            )
            .withPropertyName("commonsResources")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        inputs
            .files(
                ardoiseScanDirs.map { dir ->
                    fileTree(dir) { include("**/*.kt", "**/*.java", "**/*.xml") }
                }
            )
            .withPropertyName("notesSources")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.dir(ardoiseKotlinDir)
        outputs.dir(ardoiseResourcesDir)
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    "--commons-res",
                    commonsResDir.asFile.absolutePath,
                    "--notes-res",
                    notesResDir.asFile.absolutePath,
                    "--kotlin-out",
                    ardoiseKotlinDir.get().asFile.absolutePath,
                    "--resources-out",
                    ardoiseResourcesDir.get().asFile.absolutePath,
                    "--package",
                    ardoisePackage,
                    "--res-package",
                    resourcesPackage,
                ) + ardoiseScanDirs.flatMap { listOf("--scan", it.asFile.absolutePath) }
            }
        )
    }

kotlin.sourceSets.named("main") { kotlin.srcDir(files(ardoiseKotlinDir).builtBy(generateArdoise)) }

compose.resources {
    packageOfResClass = resourcesPackage
    generateResClass = always
    customDirectory(
        sourceSetName = "main",
        directoryProvider = generateArdoise.map { ardoiseResourcesDir.get() },
    )
}

// Les composants Compose du PC sont écrits à la main d'après ceux de Commons. Toute modification de
// ces sources de Commons fait échouer checkArdoiseSources (dans :desktop:check) : revoir les
// composants de desktop/src/main/kotlin/…/ardoise, puis ./gradlew :desktop:updateArdoiseSources.
val ardoiseFollowedSources =
    fileTree(commonsModuleDir) {
        include(
            "src/main/res/values*/ardoise_components.xml",
            "src/main/res/values*/ardoise_themes.xml",
            "src/main/kotlin/com/klaver/commons/compose/theme/ardoise/*.kt",
            "src/main/kotlin/com/klaver/commons/compose/components/ardoise/*.kt",
        )
    }
val ardoiseSourcesFile = layout.projectDirectory.file("ardoise-sources.sha256")

fun ardoiseFingerprints(base: File, files: Iterable<File>): String =
    files
        .map { file ->
            val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            digest.joinToString("") { "%02x".format(it) } +
                "  " +
                file.relativeTo(base).invariantSeparatorsPath
        }
        .sortedBy { it.substringAfter("  ") }
        .joinToString("\n", postfix = "\n")

val checkArdoiseSources =
    tasks.register("checkArdoiseSources") {
        group = "verification"
        description = "Vérifie que les sources des composants Ardoise de Commons n'ont pas changé."
        val followed = ardoiseFollowedSources
        val base = commonsModuleDir.asFile
        val reference = ardoiseSourcesFile.asFile
        inputs.files(followed).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.file(reference)
        doLast {
            val expected = reference.readLines().filter { it.isNotBlank() }.toSet()
            val actual =
                ardoiseFingerprints(base, followed.files).lines().filter { it.isNotBlank() }.toSet()
            if (expected != actual) {
                val changed =
                    (expected - actual).map { it.substringAfter("  ") } +
                        (actual - expected).map { it.substringAfter("  ") }
                throw GradleException(
                    "Ardoise a changé dans Commons : ${changed.distinct().sorted()}.\n" +
                        "Reporter le changement dans les composants Compose du PC " +
                        "(desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise), puis lancer " +
                        "./gradlew :desktop:updateArdoiseSources."
                )
            }
        }
    }

tasks.register("updateArdoiseSources") {
    group = "build"
    description =
        "Enregistre l'empreinte des sources Ardoise de Commons suivies par checkArdoiseSources."
    val followed = ardoiseFollowedSources
    val base = commonsModuleDir.asFile
    val reference = ardoiseSourcesFile.asFile
    doLast { reference.writeText(ardoiseFingerprints(base, followed.files)) }
}

tasks.named("check") { dependsOn(checkArdoiseSources) }
