@file:OptIn(ExperimentalRoborazziApi::class)

import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Linux app (Compose Desktop). Launch options: see LaunchOptions.kt and
// docs/agent/desktop-commandes.md.
plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(commonsLibs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.ktfmt)
}

val javaTarget = commonsLibs.versions.app.build.kotlinJVMTarget.get()

// Shared design (sous-étape 08): the generator is a separate source set, run before compilation
val ardoiseGenerator: SourceSet = sourceSets.create("ardoiseGenerator")

kotlin { compilerOptions { jvmTarget.set(JvmTarget.fromTarget(javaTarget)) } }

java {
    sourceCompatibility = JavaVersion.toVersion(javaTarget)
    targetCompatibility = JavaVersion.toVersion(javaTarget)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    // Shared design (sous-étape 08)
    implementation(libs.compose.desktop.material3)
    implementation(libs.compose.components.resources)
    // Encrypted database (sous-étape 06)
    implementation(libs.sqlite.jdbc.crypt)
    // Backups in the format of Notes Android (sous-étape 15): password-protected ZIP (AES),
    // the library Android uses
    implementation(libs.zip4j)
    // Image processing of the documents (archive/document-scanning, sous-étape 03), with OpenCV JVM
    // (openpnp jar); the native library is loaded by OpenCvNative, never from /tmp
    implementation(project(":scan-core"))
    // PDF of the documents (sous-étape 14): Apache PDFBox 2.0, with the same code as Android
    // (scan-core/src/pdfbox/, alias in documentpdf/PdfBoxLibrary.kt)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    // The crop tests, shared with Android (scan-core/src/cropTest/, taken from FairScan)
    testImplementation(libs.assertj)
    testImplementation(libs.compose.desktop.ui.test.junit4)
    testImplementation(libs.roborazzi.compose.desktop)
    testImplementation(libs.kotlinx.coroutines.test)
    // Shared design (sous-étape 08): the Compose compiler, applied to the module, requires the
    // Compose runtime on the classpath of the generator (which does not use it); generator tests
    "ardoiseGeneratorCompileOnly"(compose.runtime)
    testImplementation(ardoiseGenerator.output)
}

val mainClassName = "com.klaver.notes.desktop.MainKt"

// JVM options of the app (run, captureWindow, launcher, package): the X11 class of the windows
// is named like the entry of the applications menu (sous-étape 16, Main.kt, nameWindowClass)
val appJvmArgs = listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")

compose.desktop {
    application {
        mainClass = mainClassName
        jvmArgs += appJvmArgs
    }
}

// OpenCV (archive/document-scanning, sous-étape 03): the native library of Linux x86-64 is
// extracted from the openpnp jar into build/native, from where run, launcher, captureWindow and the
// tests load it (property notes.opencv.library, OpenCvNative); the package puts it in its native/
// folder. Never nu.pattern.OpenCV.loadLocally(), which extracts it into /tmp at every launch.
val openCvJarPrefix = "opencv-"
val openCvNativeEntry = "nu/pattern/opencv/linux/x86_64/libopencv_java490.so"
val openCvLibraryName = openCvNativeEntry.substringAfterLast('/')
val openCvNativeFile = layout.buildDirectory.file("native/$openCvLibraryName")

fun openCvJar(files: Iterable<File>): File = files.single {
    it.isFile && it.name.startsWith(openCvJarPrefix) && it.extension == "jar"
}

val extractOpenCvNative =
    tasks.register("extractOpenCvNative") {
        description = "Sort la bibliothèque native d'OpenCV (Linux x86-64) du jar d'openpnp."
        val runtime = configurations.named("runtimeClasspath")
        inputs.files(runtime)
        outputs.file(openCvNativeFile)
        doLast {
            val target = openCvNativeFile.get().asFile
            target.parentFile.mkdirs()
            ZipFile(openCvJar(runtime.get().files)).use { zip ->
                zip.getInputStream(zip.getEntry(openCvNativeEntry)).use { input ->
                    target.outputStream().use { input.copyTo(it) }
                }
            }
        }
    }

/** `-Dnotes.opencv.library=<build/native/…>`, for what runs the app or its tests from Gradle. */
fun openCvLibraryArgument() = "-Dnotes.opencv.library=${openCvNativeFile.get().asFile.absolutePath}"

// (run is declared by the Compose plugin after this script)
tasks
    .withType<JavaExec>()
    .matching { it.name == "run" }
    .configureEach {
        dependsOn(extractOpenCvNative)
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf(openCvLibraryArgument()) })
    }

roborazzi {
    // Reference images of the interface tests (offscreen rendering), like android/src/screenshots
    outputDir.set(file("src/screenshots"))
    compare { outputDir.set(file("build/outputs/screenshots_comparison")) }
}

tasks.test {
    dependsOn(extractOpenCvNative)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf(openCvLibraryArgument()) })
    // DesktopDropTest: a fake AWT peer for drag and drop (what the window answers to the
    // desktop), set in the DropTargetContext of the real Compose target
    jvmArgs("--add-opens=java.desktop/java.awt.dnd=ALL-UNNAMED")
    // The tests must never touch the real data folder of the user
    val testDataDir = layout.buildDirectory.dir("tmp/test-data")
    environment("NOTES_DATA_DIR", testDataDir.get().asFile.absolutePath)
    // … nor their configuration (start with the session: ~/.config/autostart, sous-étape 16)
    val testConfigDir = layout.buildDirectory.dir("tmp/test-config")
    environment("XDG_CONFIG_HOME", testConfigDir.get().asFile.absolutePath)
    // … nor their home folder: the font cache of PDFBox (~/.pdfbox.cache otherwise, A8 of
    // the final review of archive/document-scanning)
    val pdfBoxCacheDir = layout.buildDirectory.dir("tmp/test-cache/pdfbox")
    systemProperty("pdfbox.fontcache", pdfBoxCacheDir.get().asFile.absolutePath)
    doFirst {
        testDataDir.get().asFile.mkdirs()
        testConfigDir.get().asFile.mkdirs()
        pdfBoxCacheDir.get().asFile.mkdirs()
    }
    // The modules of the app, for CreditsModulesTest (each one is in the credits of :shared)
    val runtimeClasspath = configurations.runtimeClasspath
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            val modules =
                runtimeClasspath
                    .get()
                    .incoming
                    .resolutionResult
                    .allComponents
                    .mapNotNull { it.id as? ModuleComponentIdentifier }
                    .map { "${it.group}:${it.module}" }
                    .distinct()
                    .sorted()
            listOf("-Dnotes.runtimeModules=" + modules.joinToString(","))
        }
    )
    // Database schema (sous-étape 06): -Pnotes.schema.record records
    // desktop/schemas/<version>.sql
    if (providers.gradleProperty("notes.schema.record").isPresent) {
        systemProperty("notes.schema.record", "true")
    }
}

// Launches the real window, records a PNG capture of its content (rendered by the app itself, not
// a screenshot) in desktop/build/captures/window.png, then closes the app. Temporary data folder
// in build/. Parameters: -Pcapture.file=<png>, -Pcapture.delay=<ms>,
// -Pcapture.devices (devices screen), -Pcapture.sampleData (sample data),
// -Pcapture.theme=dark, -Pcapture.note=<identity> (a note in the editor).
tasks.register<JavaExec>("captureWindow") {
    group = "verification"
    description = "Ouvre l'app, capture le contenu de sa fenêtre en PNG, puis la ferme."
    val runtime = sourceSets.main.get().runtimeClasspath
    classpath = runtime
    mainClass.set(mainClassName)
    jvmArgs(appJvmArgs)
    dependsOn(extractOpenCvNative)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf(openCvLibraryArgument()) })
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
    // Main screen (sous-étape 09): -Pcapture.sampleData fills the (empty) database with the sample
    // data, -Pcapture.theme=light|dark forces the theme
    val sampleData = providers.gradleProperty("capture.sampleData")
    val theme = providers.gradleProperty("capture.theme")
    // Editor (sous-étape 10): -Pcapture.note=<identity> opens that note (with the sample data:
    // 5a3b1e00000000000000000000000001 for the first one)
    val note = providers.gradleProperty("capture.note")
    // Settings (sous-étape 14): -Pcapture.settings opens the settings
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
                // The capture announces nothing on the network; with -Pcapture.devices, the devices
                // screen, on a port chosen by the system
                if (devicesScreen.isPresent) {
                    listOf("--devices", "--sync-port", "0", "--no-discovery")
                } else {
                    listOf("--no-sync")
                }
        }
    )
    // Trial folder (sous-étape 23): the mark that allows --sample-data in it, set here for a
    // capture folder made before it too
    doFirst {
        val folder = dataDir.get().asFile
        folder.mkdirs()
        File(folder, ".notes-trial").createNewFile()
    }
    outputs.upToDateWhen { false }
}

// Direct launch script (no Gradle between the app and the shell):
// desktop/build/launcher/notes-desktop [options]. Useful for the mode without a window, which is
// stopped with SIGTERM (kill) or Ctrl+C.
tasks.register("launcher") {
    group = "application"
    description = "Écrit build/launcher/notes-desktop, qui lance l'app avec la JVM de Gradle."
    val runtime = sourceSets.main.get().runtimeClasspath
    val javaHome = providers.systemProperty("java.home")
    val script = layout.buildDirectory.file("launcher/notes-desktop")
    inputs.files(runtime)
    inputs.property("javaHome", javaHome)
    dependsOn(extractOpenCvNative)
    outputs.file(script)
    doLast {
        val file = script.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |#!/bin/sh
            |exec '${javaHome.get()}/bin/java' ${appJvmArgs.joinToString(" ")} '${openCvLibraryArgument()}' -cp '${runtime.asPath}' $mainClassName "${'$'}@"
            |"""
                .trimMargin()
        )
        file.setExecutable(true)
    }
}

ktfmt { kotlinLangStyle() }

// Used by the .scripts/pre-commit hook (paths relative to this module)
tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(projectDir)
    include("**/*.kt")
    exclude("build/**")
}

// --- Shared design in Compose (sous-étape 08) ---
// The shared design is generated from the sources of ../commons (never copied by hand):
// colours, dimensions, typography, curves, icons (Kotlin), strings of Notes and font
// (Compose resources). Output in build/generated/ardoise, made again as soon as a source changes.
// The generator fails on any design resource it cannot translate.
// Details: archive/app-linux-synchro/08-design-compose.md.
val commonsModuleDir = rootProject.layout.projectDirectory.dir("../commons/commons")
val commonsResDir = commonsModuleDir.dir("src/main/res")
// Other Commons modules read as part of Commons: :credits holds Figtree and the strings of the
// credits since its commit 4db405856
val commonsExtraResDirs =
    listOf(rootProject.layout.projectDirectory.dir("../commons/credits/src/main/res"))
val notesResDir = rootProject.layout.projectDirectory.dir("android/src/main/res")
val ardoiseKotlinDir = layout.buildDirectory.dir("generated/ardoise/kotlin")
val ardoiseResourcesDir = layout.buildDirectory.dir("generated/ardoise/composeResources")
// Code and resources where to look for the Commons strings that Notes uses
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
                commonsExtraResDirs.map { dir ->
                    fileTree(dir) { include("values*/**", "font/**") }
                }
            )
            .withPropertyName("commonsExtraResources")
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
                ) +
                    ardoiseScanDirs.flatMap { listOf("--scan", it.asFile.absolutePath) } +
                    commonsExtraResDirs.flatMap { listOf("--extra-res", it.asFile.absolutePath) }
            }
        )
    }

kotlin.sourceSets.named("main") { kotlin.srcDir(files(ardoiseKotlinDir).builtBy(generateArdoise)) }

// PDF of a document (archive/document-scanning, sous-étape 14): the same code and the same tests
// as Android, compiled here on Apache PDFBox
kotlin.sourceSets.named("main") {
    kotlin.srcDir("../scan-core/src/pdfbox/kotlin")
    // The crop of a page, the same as on Android (sous-étape 19): on Compose, so compiled
    // by each app, like the PDF
    kotlin.srcDir("../scan-core/src/crop/kotlin")
}

kotlin.sourceSets.named("test") {
    kotlin.srcDir("../scan-core/src/pdfboxTest/kotlin")
    kotlin.srcDir("../scan-core/src/cropTest/kotlin")
    // The reference pages (FairScan photos, pages of the computer compared on the Pixel 7): a page
    // reworked by the Linux app is the one of these records (DocumentReworksTest)
    kotlin.srcDir("../scan-core/src/reworkContract/kotlin")
}

sourceSets.named("test") { resources.srcDir("../scan-core/src/fixtures") }

// Texts of "Credits and licenses" (sous-étape 20b of archive/document-scanning): licences and
// notices of shared/credits/, and the GPL v3 from LICENSE.md, in the resources under credits/
// (the same texts as the Android app, creditTexts task of android/build.gradle.kts)
val creditTexts =
    tasks.register<Sync>("creditTexts") {
        into(layout.buildDirectory.dir("generated/creditTexts"))
        into("credits") {
            from(rootProject.layout.projectDirectory.dir("shared/credits"))
            from(rootProject.layout.projectDirectory.file("LICENSE.md")) {
                into("licenses")
                rename { "GPL-3.0.txt" }
            }
        }
    }

sourceSets.named("main") {
    resources.srcDir(files(layout.buildDirectory.dir("generated/creditTexts")).builtBy(creditTexts))
}

compose.resources {
    packageOfResClass = resourcesPackage
    generateResClass = always
    customDirectory(
        sourceSetName = "main",
        directoryProvider = generateArdoise.map { ardoiseResourcesDir.get() },
    )
}

// The Compose components of the computer are written by hand after those of Commons. Any change of
// these Commons sources makes checkArdoiseSources fail (in :desktop:check): review the
// components of desktop/src/main/kotlin/…/ardoise, then ./gradlew :desktop:updateArdoiseSources.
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

// --- Published screenshots (docs/agent/documentation-site.md) ---
// The images of README.md are Roborazzi references (ReadmeScreenshotTest here,
// ReadmeScreenshotTests in :android); those of the computer are framed into docs/readme by
// scripts/readme-desktop-frames.py, which records their fingerprints in docs/readme/sources.sha256.
// ./gradlew updatePublishedScreenshots records and frames them all, ./gradlew
// checkPublishedScreenshots compares them with what the apps draw (root build.gradle.kts).
val publishedScreenshotsMessage =
    "Images publiées (README) pas à jour : lancer ./gradlew updatePublishedScreenshots, les " +
        "regarder, puis les committer (docs/agent/documentation-site.md)."
val publishedScreenshotsRun =
    gradle.startParameter.taskNames.any {
        it.substringAfterLast(':').endsWith("PublishedScreenshots")
    }

// With updatePublishedScreenshots or checkPublishedScreenshots, the tests (and so
// recordRoborazziJvm, verifyRoborazziJvm) run the README images only
if (publishedScreenshotsRun) {
    tasks.test {
        filter.includeTestsMatching("*.ReadmeScreenshotTest")
        val message = publishedScreenshotsMessage
        afterSuite(
            KotlinClosure2<TestDescriptor, TestResult, Unit>({ suite, result ->
                if (suite.parent == null && result.failedTestCount > 0) logger.error(message)
            })
        )
    }
}

val readmeDir = rootProject.layout.projectDirectory.dir("docs/readme")
val readmeManifest = readmeDir.file("sources.sha256")
val readmeReferences = fileTree("src/screenshots") { include("Readme_*.png") }

tasks.register<Exec>("frameReadmeScreenshots") {
    group = "documentation"
    description = "Met les images Readme_* du PC dans un cadre de fenêtre, dans docs/readme."
    mustRunAfter("recordRoborazziJvm", "test")
    workingDir = rootProject.projectDir
    commandLine("python3", "-I", "scripts/readme-desktop-frames.py")
}

val checkReadmeFrames =
    tasks.register("checkReadmeFrames") {
        group = "verification"
        description =
            "Vérifie que les images du PC de docs/readme sont faites des références Readme_* actuelles."
        val root = rootProject.projectDir
        val manifest = readmeManifest.asFile
        val references = readmeReferences
        val images = fileTree(readmeDir) { include("*.png") }
        val message = publishedScreenshotsMessage
        inputs.files(references, images).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.file(manifest)
        outputs.upToDateWhen { true }
        doLast {
            val expected = manifest.readLines().filter { it.isNotBlank() }.toSet()
            val listed = expected.map { it.substringAfter("  ") }.toSet()
            val actual =
                ardoiseFingerprints(root, listed.map { File(root, it) }.filter { it.isFile })
                    .lines()
                    .filter { it.isNotBlank() }
                    .toSet()
            val changed =
                (expected - actual).map { it.substringAfter("  ") } +
                    (references.files + images.files)
                        .map { it.relativeTo(root).invariantSeparatorsPath }
                        .filter { it !in listed }
            if (changed.isNotEmpty()) {
                throw GradleException("${changed.distinct().sorted()} : $message")
            }
        }
    }

tasks.named("check") { dependsOn(checkReadmeFrames) }

// --- Debian package (sous-étape 16) ---
// ./gradlew :desktop:packageDebian → build/package/notes-desktop_<version>_amd64.deb (built,
// never installed). Content: /usr/lib/notes-desktop (native launcher, JVM reduced to what the app
// uses, jar of the app and of its libraries, native libraries of SQLite and OpenCV),
// /usr/bin/notes-desktop, the entry of the applications menu, the icon, the polkit action of the
// hidden notes (13), and the entry for starting with the session that the app copies into
// ~/.config/autostart when the user turns it on. The JVM and the launcher come from a JDK that has
// jlink, its jmods and jpackage (the JBR of Android Studio has none): -Pnotes.packageJdk=<folder>,
// NOTES_PACKAGE_JDK, otherwise the JBR 21 installed by mise
// (mise install java@jetbrains-21.0.11-b1163.125).
val packageName = "notes-desktop"
val packageVersion = providers.gradleProperty("app.versionName")
val packageInstallDir = "/usr/lib/$packageName"
val packageDir = layout.buildDirectory.dir("package")
// What the app uses of the JDK (jdeps by :desktop:suggestRuntimeModules, plus the language data
// and the EC keys of the TLS of the sync)
val packageModules =
    listOf(
        "java.base",
        "java.desktop",
        "java.logging",
        "java.sql",
        // XML of the JDK: Evernote imports and old XML backups (sous-étape 15), jsoup
        "java.xml",
        "jdk.unsupported",
        "jdk.crypto.ec",
        "jdk.localedata",
    )
val packageJdk: Provider<File> =
    providers
        .gradleProperty("notes.packageJdk")
        .orElse(providers.environmentVariable("NOTES_PACKAGE_JDK"))
        .map { file(it) }
        .orElse(
            provider {
                File(System.getProperty("user.home"), ".local/share/mise/installs/java")
                    .listFiles { dir -> dir.name.startsWith("jetbrains-21.") }
                    .orEmpty()
                    .filter { File(it, "jmods").isDirectory && File(it, "bin/jpackage").isFile }
                    .maxByOrNull { it.name }
            }
        )

fun packageTool(name: String): String {
    val jdk =
        packageJdk.orNull
            ?: throw GradleException(
                "Aucun JDK pour le paquet (jlink, jmods, jpackage) : " +
                    "mise install java@jetbrains-21.0.11-b1163.125, ou -Pnotes.packageJdk=<dossier>"
            )
    val tool = File(jdk, "bin/$name")
    if (!tool.canExecute() || !File(jdk, "jmods").isDirectory) {
        throw GradleException("$jdk n'a pas $name ou ses jmods : il faut un JDK complet")
    }
    return tool.absolutePath
}

/** A string of Notes Android in all its languages: `""` (default), `fr`, `pt_BR`… */
fun androidTranslations(name: String): Map<String, String> {
    val regex = Regex("<string name=\"$name\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
    return notesResDir.asFile
        .listFiles { dir -> dir.name == "values" || dir.name.startsWith("values-") }
        .orEmpty()
        .mapNotNull { dir ->
            val qualifier = dir.name.removePrefix("values").removePrefix("-")
            val locale =
                when {
                    qualifier.isEmpty() -> ""
                    qualifier.matches(Regex("[a-z]{2,3}")) -> qualifier
                    qualifier.matches(Regex("[a-z]{2,3}-r[A-Z]{2}")) -> qualifier.replace("-r", "_")
                    else -> return@mapNotNull null
                }
            val text =
                File(dir, "strings.xml")
                    .takeIf { it.isFile }
                    ?.readText()
                    ?.let { regex.find(it)?.groupValues?.get(1) } ?: return@mapNotNull null
            locale to text.replace("\\'", "'").replace("\\\"", "\"").trim()
        }
        .toMap()
        .toSortedMap()
}

/** `Key=text` then `Key[fr]=text`… for a desktop entry. */
fun desktopEntryKey(key: String, texts: Map<String, String>): String =
    texts.entries.joinToString("\n") { (locale, text) ->
        if (locale.isEmpty()) "$key=$text" else "$key[$locale]=$text"
    }

val packageEntries = layout.buildDirectory.dir("package/entries")

// Entry of the applications menu and entry for starting with the session, with the translations of
// Notes (desktop_app_comment, new_note)
val packageDesktopEntries =
    tasks.register("packageDesktopEntries") {
        group = "distribution"
        description = "Écrit les entrées de bureau du paquet (menu, démarrage avec la session)."
        inputs
            .files(fileTree(notesResDir) { include("values*/strings.xml") })
            .withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.dir(packageEntries)
        doLast {
            val dir = packageEntries.get().asFile
            dir.mkdirs()
            val comment = desktopEntryKey("Comment", androidTranslations("desktop_app_comment"))
            File(dir, "com.klaver.notes.desktop")
                .writeText(
                    """
                    |[Desktop Entry]
                    |Type=Application
                    |Name=Notes
                    |$comment
                    |Icon=com.klaver.notes
                    |Exec=$packageName %U
                    |TryExec=$packageName
                    |Terminal=false
                    |Categories=Office;Utility;
                    |Keywords=notes;lists;checklist;todo;sync;
                    |StartupNotify=true
                    |StartupWMClass=com.klaver.notes
                    |SingleMainWindow=true
                    |Actions=new-note;
                    |
                    |[Desktop Action new-note]
                    |${desktopEntryKey("Name", androidTranslations("new_note"))}
                    |Exec=$packageName --new-note
                    |"""
                        .trimMargin()
                )
            // Copied by the app (Settings > Desktop > Start with the session) into
            // ~/.config/autostart/com.klaver.notes.desktop: the app starts in the system tray
            File(dir, "com.klaver.notes-autostart.desktop")
                .writeText(
                    """
                    |[Desktop Entry]
                    |Type=Application
                    |Name=Notes
                    |$comment
                    |Icon=com.klaver.notes
                    |Exec=/usr/bin/$packageName --background
                    |Terminal=false
                    |NoDisplay=true
                    |X-GNOME-Autostart-enabled=true
                    |X-KDE-autostart-phase=2
                    |"""
                        .trimMargin()
                )
        }
    }

// The jar of the app and its libraries; those of SQLite and OpenCV without their native
// libraries (16 MB and 350 MB for all systems), their native libraries of Linux x86-64 apart
// (loaded from the package, never extracted into /tmp at every launch)
val sqliteJarName = "sqlite-jdbc"
val packageInput = layout.buildDirectory.dir("package/input")
val packageInputTask =
    tasks.register("packageInput") {
        group = "distribution"
        description = "Rassemble les jars de l'app pour le paquet."
        val runtime = sourceSets.main.get().runtimeClasspath
        val appJar = tasks.named<Jar>("jar")
        dependsOn(appJar, packageDesktopEntries)
        inputs.files(runtime, appJar)
        inputs.dir(packageEntries)
        outputs.dir(packageInput)
        doLast {
            val dir = packageInput.get().asFile
            dir.deleteRecursively()
            File(dir, "native").mkdirs()
            val jars = runtime.files.filter { it.isFile && it.extension == "jar" }
            val sqlite = jars.single { it.name.startsWith("$sqliteJarName-") }
            val openCv = openCvJar(jars)
            (jars - sqlite - openCv + appJar.get().archiveFile.get().asFile).forEach {
                it.copyTo(File(dir, it.name))
            }
            // Copies the jar without its native libraries (folder nativeFolder), and puts apart
            // the one of Linux x86-64 (entry native) in native/<library>
            fun splitNatives(jar: File, nativeFolder: String, native: String, library: String) {
                ZipFile(jar).use { zip ->
                    zip.getInputStream(zip.getEntry(native)).use { input ->
                        File(dir, "native/$library").outputStream().use { input.copyTo(it) }
                    }
                    ZipOutputStream(File(dir, jar.name).outputStream()).use { out ->
                        zip.entries().asSequence().forEach { entry ->
                            if (entry.name.startsWith(nativeFolder)) return@forEach
                            out.putNextEntry(ZipEntry(entry.name))
                            if (!entry.isDirectory) zip.getInputStream(entry).use { it.copyTo(out) }
                            out.closeEntry()
                        }
                    }
                }
            }
            splitNatives(
                sqlite,
                "org/sqlite/native/",
                "org/sqlite/native/Linux/x86_64/libsqlitejdbc.so",
                "libsqlitejdbc.so",
            )
            splitNatives(openCv, "nu/pattern/opencv/", openCvNativeEntry, openCvLibraryName)
            File(packageEntries.get().asFile, "com.klaver.notes-autostart.desktop")
                .copyTo(File(dir, "com.klaver.notes-autostart.desktop"))
        }
    }

val packageRuntime =
    tasks.register<Exec>("packageRuntime") {
        group = "distribution"
        description = "JVM réduite aux modules dont l'app se sert (jlink)."
        val output = packageDir.map { it.dir("runtime") }
        inputs.property("modules", packageModules)
        // The language data (dates, numbers) of the languages of Notes only: jdk.localedata
        // has them all (about thirty MB)
        val locales =
            listOf("en", "en-*") +
                notesResDir.asFile
                    .listFiles { dir -> dir.name.matches(Regex("values-[a-z]{2,3}(-r[A-Z]{2})?")) }
                    .orEmpty()
                    .map { it.name.removePrefix("values-").substringBefore("-r") }
                    .distinct()
                    .sorted()
                    .flatMap { listOf(it, "$it-*") }
        inputs.property("locales", locales)
        inputs.property("jdk", packageJdk.map { it.absolutePath }.orElse(""))
        outputs.dir(output)
        doFirst {
            output.get().asFile.deleteRecursively()
            executable = packageTool("jlink")
        }
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    "--add-modules",
                    packageModules.joinToString(","),
                    "--include-locales=${locales.joinToString(",")}",
                    "--strip-debug",
                    "--no-header-files",
                    "--no-man-pages",
                    "--output",
                    output.get().asFile.absolutePath,
                )
            }
        )
    }

val packageAppFolder =
    tasks.register<Exec>("packageAppFolder") {
        group = "distribution"
        description = "Lanceur natif et dossier de l'app (jpackage --type app-image)."
        dependsOn(packageInputTask, packageRuntime)
        val output = packageDir.map { it.dir("app-image") }
        inputs.dir(packageInput)
        inputs.dir(packageDir.map { it.dir("runtime") })
        inputs.property("version", packageVersion)
        outputs.dir(output)
        doFirst {
            output.get().asFile.deleteRecursively()
            executable = packageTool("jpackage")
        }
        argumentProviders.add(
            CommandLineArgumentProvider {
                val javaOptions =
                    appJvmArgs +
                        listOf(
                            // $APPDIR: lib/app of the installed app, replaced by the launcher
                            "-Dorg.sqlite.lib.path=\$APPDIR/native",
                            "-Dorg.sqlite.lib.name=libsqlitejdbc.so",
                            "-Dnotes.opencv.library=\$APPDIR/native/$openCvLibraryName",
                            "-Dnotes.autostart.entry=\$APPDIR/com.klaver.notes-autostart.desktop",
                        )
                listOf(
                    "--type",
                    "app-image",
                    "--name",
                    packageName,
                    "--app-version",
                    packageVersion.get(),
                    "--input",
                    packageInput.get().asFile.absolutePath,
                    "--main-jar",
                    tasks.named<Jar>("jar").get().archiveFileName.get(),
                    "--main-class",
                    mainClassName,
                    "--runtime-image",
                    packageDir.get().dir("runtime").asFile.absolutePath,
                    "--dest",
                    output.get().asFile.absolutePath,
                ) + javaOptions.flatMap { listOf("--java-options", it) }
            }
        )
    }

tasks.register("packageDebian") {
    group = "distribution"
    description = "Construit le paquet Debian de l'app PC (sans l'installer)."
    dependsOn(packageAppFolder, packageDesktopEntries, generateArdoise)
    val tree = packageDir.map { it.dir("deb") }
    val icon = ardoiseResourcesDir.map { it.file("files/com.klaver.notes.svg") }
    val policy = layout.projectDirectory.file("polkit/com.klaver.notes.policy")
    val license = rootProject.layout.projectDirectory.file("LICENSE.md")
    inputs.dir(packageDir.map { it.dir("app-image") })
    inputs.dir(packageEntries)
    inputs.file(icon)
    inputs.file(policy)
    outputs.dir(tree)
    outputs.file(packageVersion.map { packageDir.get().file("${packageName}_${it}_amd64.deb") })
    doLast {
        val root = tree.get().asFile
        root.deleteRecursively()
        fun into(path: String) = File(root, path.removePrefix("/")).apply { mkdirs() }
        val image = packageDir.get().dir("app-image/$packageName").asFile
        val installDir = into(packageInstallDir)
        // cp -a: the execute permissions (launcher, java, jspawnhelper) stay
        providers
            .exec { commandLine("cp", "-a", "${image.absolutePath}/.", installDir.absolutePath) }
            .result
            .get()
            .assertNormalExitValue()
        // The native launcher finds its folder through /proc/self/exe: a link is enough (relative,
        // as Debian wants, and valid in the package folder, which Gradle walks through)
        Files.createSymbolicLink(
            File(into("/usr/bin"), packageName).toPath(),
            Path.of("../lib/$packageName/bin/$packageName"),
        )
        File(packageEntries.get().asFile, "com.klaver.notes.desktop")
            .copyTo(File(into("/usr/share/applications"), "com.klaver.notes.desktop"))
        icon
            .get()
            .asFile
            .copyTo(File(into("/usr/share/icons/hicolor/scalable/apps"), "com.klaver.notes.svg"))
        policy.asFile.copyTo(File(into("/usr/share/polkit-1/actions"), policy.asFile.name))
        val docDir = into("/usr/share/doc/$packageName")
        File(docDir, "copyright")
            .writeText(
                "Notes (app PC), fork de NotallyX.\n\nLicence : GNU GPL v3.\n\n" +
                    license.asFile.readText()
            )
        // Permissions: 755 for folders and executables, 644 for the rest
        root.walkTopDown().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) return@forEach
            val executable = file.isDirectory || file.canExecute()
            Files.setPosixFilePermissions(
                file.toPath(),
                PosixFilePermissions.fromString(if (executable) "rwxr-xr-x" else "rw-r--r--"),
            )
        }
        val installedKb =
            root.walkTopDown().filter { it.isFile }.sumOf { it.length() }.div(1024).toInt()
        val debian = into("/DEBIAN")
        // Neutral maintainer (sous-étape 21): no personal address; ".invalid" (RFC 2606)
        // says it is not an address to write to. To be replaced if the package is distributed
        File(debian, "control")
            .writeText(
                """
                |Package: $packageName
                |Version: ${packageVersion.get()}
                |Architecture: amd64
                |Maintainer: Notes for Linux <noreply@notes.invalid>
                |Installed-Size: $installedKb
                |Section: utils
                |Priority: optional
                |Depends: ffmpeg, polkitd, libc6, libgcc-s1, libstdc++6, zlib1g, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libfreetype6, libfontconfig1, libgl1, libasound2t64 | libasound2
                |Recommends: kdialog | zenity, polkit-1-auth-agent
                |Description: Notes and lists synchronised with your phone
                | The Linux app of Notes: the same notes and lists as on the phone, synchronised
                | directly on the local network, without a server. Runs in the system tray.
                |"""
                    .trimMargin()
            )
        val deb = packageDir.get().file("${packageName}_${packageVersion.get()}_amd64.deb").asFile
        providers
            .exec {
                commandLine(
                    "dpkg-deb",
                    "--root-owner-group",
                    "-Zxz",
                    "--build",
                    root.absolutePath,
                    deb.absolutePath,
                )
            }
            .result
            .get()
            .assertNormalExitValue()
        // Checks the desktop entries when the tool is there (desktop-file-utils)
        if (File("/usr/bin/desktop-file-validate").canExecute()) {
            val check = providers.exec {
                commandLine(
                    "desktop-file-validate",
                    File(root, "usr/share/applications/com.klaver.notes.desktop").path,
                    File(installDir, "lib/app/com.klaver.notes-autostart.desktop").path,
                )
                isIgnoreExitValue = true
            }
            val output = check.standardOutput.asText.get() + check.standardError.asText.get()
            if (check.result.get().exitValue != 0 || output.contains("error:")) {
                throw GradleException("Entrée de bureau invalide :\n$output")
            }
        }
        logger.lifecycle("Paquet : ${deb.absolutePath} (${deb.length() / 1024 / 1024} Mo)")
    }
}
