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

// App Linux (Compose Desktop). Options de lancement : voir LaunchOptions.kt et
// docs/agent/desktop-commandes.md.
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
    // Sauvegardes au format de Notes Android (sous-étape 15) : ZIP protégé par mot de passe (AES),
    // la bibliothèque dont Android se sert
    implementation(libs.zip4j)
    // Traitement d'images des documents (archive/document-scanning, sous-étape 03), avec OpenCV JVM
    // (jar d'openpnp) ; la bibliothèque native est chargée par OpenCvNative, jamais depuis /tmp
    implementation(project(":scan-core"))
    // PDF des documents (sous-étape 14) : Apache PDFBox 2.0, sous le même code qu'Android
    // (scan-core/src/pdfbox/, alias dans documentpdf/PdfBoxLibrary.kt)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    // Les tests du recadrage, communs avec Android (scan-core/src/cropTest/, repris de FairScan)
    testImplementation(libs.assertj)
    testImplementation(libs.compose.desktop.ui.test.junit4)
    testImplementation(libs.roborazzi.compose.desktop)
    testImplementation(libs.kotlinx.coroutines.test)
    // Ardoise (sous-étape 08) : le compilateur Compose, appliqué à tout le module, exige le runtime
    // Compose sur le classpath du générateur (qui ne s'en sert pas) ; tests du générateur
    "ardoiseGeneratorCompileOnly"(compose.runtime)
    testImplementation(ardoiseGenerator.output)
}

val mainClassName = "com.klaver.notes.desktop.MainKt"

// Options de la JVM de l'app (run, captureWindow, launcher, paquet) : la classe X11 des fenêtres
// est nommée comme l'entrée du menu des applications (sous-étape 16, Main.kt, nameWindowClass)
val appJvmArgs = listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")

compose.desktop {
    application {
        mainClass = mainClassName
        jvmArgs += appJvmArgs
    }
}

// OpenCV (archive/document-scanning, sous-étape 03) : la bibliothèque native de Linux x86-64 sort
// du
// jar d'openpnp vers build/native, d'où la chargent run, launcher, captureWindow et les tests
// (propriété notes.opencv.library, OpenCvNative) ; le paquet la met dans son dossier native/.
// Jamais nu.pattern.OpenCV.loadLocally(), qui l'extrait dans /tmp à chaque lancement.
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

// (run est déclarée par le plugin Compose après ce script)
tasks
    .withType<JavaExec>()
    .matching { it.name == "run" }
    .configureEach {
        dependsOn(extractOpenCvNative)
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf(openCvLibraryArgument()) })
    }

roborazzi {
    // Images de référence des tests d'interface (rendu hors écran), comme android/src/screenshots
    outputDir.set(file("src/screenshots"))
    compare { outputDir.set(file("build/outputs/screenshots_comparison")) }
}

tasks.test {
    dependsOn(extractOpenCvNative)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf(openCvLibraryArgument()) })
    // DesktopDropTest : un faux pair d'AWT pour le glisser-déposer (ce que la fenêtre répond au
    // bureau), posé dans le DropTargetContext de la vraie cible de Compose
    jvmArgs("--add-opens=java.desktop/java.awt.dnd=ALL-UNNAMED")
    // Les tests ne doivent jamais toucher au vrai dossier de données de l'utilisateur
    val testDataDir = layout.buildDirectory.dir("tmp/test-data")
    environment("NOTES_DATA_DIR", testDataDir.get().asFile.absolutePath)
    // … ni à sa configuration (démarrage avec la session : ~/.config/autostart, sous-étape 16)
    val testConfigDir = layout.buildDirectory.dir("tmp/test-config")
    environment("XDG_CONFIG_HOME", testConfigDir.get().asFile.absolutePath)
    // … ni à son dossier personnel : le cache des polices de PDFBox (~/.pdfbox.cache sinon, A8 de
    // la revue finale de archive/document-scanning)
    val pdfBoxCacheDir = layout.buildDirectory.dir("tmp/test-cache/pdfbox")
    systemProperty("pdfbox.fontcache", pdfBoxCacheDir.get().asFile.absolutePath)
    doFirst {
        testDataDir.get().asFile.mkdirs()
        testConfigDir.get().asFile.mkdirs()
        pdfBoxCacheDir.get().asFile.mkdirs()
    }
    // Les modules de l'app, pour CreditsModulesTest (chacun est dans les crédits de :shared)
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
    // Dossier d'essai (sous-étape 23) : la marque qui y autorise --sample-data, posée ici pour un
    // dossier de capture fait avant elle aussi
    doFirst {
        val folder = dataDir.get().asFile
        folder.mkdirs()
        File(folder, ".notes-trial").createNewFile()
    }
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
// Détails : archive/app-linux-synchro/08-ardoise-compose.md.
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

// PDF d'un document (archive/document-scanning, sous-étape 14) : le même code et les mêmes tests
// qu'Android, compilés ici sur Apache PDFBox
kotlin.sourceSets.named("main") {
    kotlin.srcDir("../scan-core/src/pdfbox/kotlin")
    // Le recadrage d'une page, le même que sur Android (sous-étape 19) : sur Compose, donc compilé
    // par chaque app, comme le PDF
    kotlin.srcDir("../scan-core/src/crop/kotlin")
}

kotlin.sourceSets.named("test") {
    kotlin.srcDir("../scan-core/src/pdfboxTest/kotlin")
    kotlin.srcDir("../scan-core/src/cropTest/kotlin")
    // Les pages de référence (photos de FairScan, pages du PC comparées sur le Pixel 7) : une page
    // retravaillée par l'app PC est celle de ces relevés (DocumentReworksTest)
    kotlin.srcDir("../scan-core/src/reworkContract/kotlin")
}

sourceSets.named("test") { resources.srcDir("../scan-core/src/fixtures") }

// Textes de « Crédits et licences » (sous-étape 20b de archive/document-scanning) : licences et
// mentions de shared/credits/, et la GPL v3 depuis LICENSE.md, dans les ressources sous credits/
// (les mêmes textes que l'app Android, tâche creditTexts d'android/build.gradle.kts)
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

// --- Paquet Debian (sous-étape 16) ---
// ./gradlew :desktop:packageDebian → build/package/notes-desktop_<version>_amd64.deb (construit,
// jamais installé). Contenu : /usr/lib/notes-desktop (lanceur natif, JVM réduite à ce que l'app
// utilise, jar de l'app et de ses bibliothèques, bibliothèques natives de SQLite et d'OpenCV),
// /usr/bin/notes-desktop,
// l'entrée du menu des applications, l'icône, l'action polkit des notes masquées (13), et l'entrée
// de démarrage avec la session que l'app copie dans ~/.config/autostart quand l'utilisateur
// l'active. La JVM et le lanceur viennent d'un JDK qui a jlink, ses jmods et jpackage (le JBR
// d'Android Studio n'en a pas) : -Pnotes.packageJdk=<dossier>, NOTES_PACKAGE_JDK, sinon le JBR 21
// installé par mise (mise install java@jetbrains-21.0.11-b1163.125).
val packageName = "notes-desktop"
val packageVersion = providers.gradleProperty("app.versionName")
val packageInstallDir = "/usr/lib/$packageName"
val packageDir = layout.buildDirectory.dir("package")
// Ce que l'app utilise du JDK (jdeps par :desktop:suggestRuntimeModules, plus les données des
// langues et les clés EC du TLS de la synchro)
val packageModules =
    listOf(
        "java.base",
        "java.desktop",
        "java.logging",
        "java.sql",
        // XML du JDK : imports Evernote et anciennes sauvegardes XML (sous-étape 15), jsoup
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

/** Une chaîne de Notes Android dans toutes ses langues : `""` (défaut), `fr`, `pt_BR`… */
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

/** `Clé=texte` puis `Clé[fr]=texte`… pour une entrée de bureau. */
fun desktopEntryKey(key: String, texts: Map<String, String>): String =
    texts.entries.joinToString("\n") { (locale, text) ->
        if (locale.isEmpty()) "$key=$text" else "$key[$locale]=$text"
    }

val packageEntries = layout.buildDirectory.dir("package/entries")

// Entrée du menu des applications et entrée de démarrage avec la session, avec les traductions de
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
            // Copiée par l'app (Réglages > Bureau > Lancer avec la session) dans
            // ~/.config/autostart/com.klaver.notes.desktop : l'app démarre dans la barre système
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

// Le jar de l'app et ses bibliothèques ; ceux de SQLite et d'OpenCV sans leurs bibliothèques
// natives
// (16 Mo et 350 Mo pour tous les systèmes), leurs bibliothèques natives de Linux x86-64 à part
// (chargées depuis le paquet, jamais extraites dans /tmp à chaque lancement)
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
            // Copie le jar sans ses bibliothèques natives (dossier nativeFolder), et met à part
            // celle de Linux x86-64 (entrée native) dans native/<library>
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
        // Les données de langue (dates, nombres) des langues de Notes seulement : jdk.localedata
        // les a toutes (une trentaine de Mo)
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
                            // $APPDIR : lib/app de l'app installée, remplacé par le lanceur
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
        // cp -a : les droits d'exécution (lanceur, java, jspawnhelper) restent
        providers
            .exec { commandLine("cp", "-a", "${image.absolutePath}/.", installDir.absolutePath) }
            .result
            .get()
            .assertNormalExitValue()
        // Le lanceur natif retrouve son dossier par /proc/self/exe : un lien suffit (relatif, comme
        // le veut Debian, et valable dans le dossier du paquet, que Gradle parcourt)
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
        // Droits : 755 pour les dossiers et les exécutables, 644 pour le reste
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
        // Mainteneur neutre (sous-étape 21) : aucune adresse personnelle ; « .invalid » (RFC 2606)
        // dit que ce n'est pas une adresse à écrire. À remplacer si le paquet est diffusé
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
        // Vérifie les entrées de bureau quand l'outil est là (desktop-file-utils)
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
