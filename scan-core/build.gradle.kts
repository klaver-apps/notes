import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.util.zip.ZipFile
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Traitement d'images des documents, commun à l'app Android et à l'app Linux (D19) : le module
// imageprocessing de FairScan v2.4.0 (commit 1f0fce5), copié une fois, en-têtes de FairScan gardés.
// JVM pur, sur l'API Java d'OpenCV : jamais de code Android ni de code PC ici.
//
// OpenCV : ce module compile contre le jar d'openpnp (API Java et bibliothèques natives de tous les
// systèmes). :android l'exclut et prend OpenCV Android ; :desktop le garde et charge la native de
// Linux depuis un fichier (OpenCvNative), jamais extraite dans /tmp.
//
// PDF d'un document (sous-étape 14) : src/pdfbox/ (l'écrivain) et src/pdfboxTest/ (ses tests, ses
// fixtures) ne sont pas compilés ici : :android les compile sur pdfbox-android, :desktop sur Apache
// PDFBox (alias des classes de PDFBox dans chaque app, documentpdf/PdfBoxLibrary.kt). Ce qui ne
// dépend pas de PDFBox (images, tailles, couche de texte) est ici, dans
// com.klaver.notes.scancore.pdf.
plugins {
    id("java-library")
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.ktfmt)
}

val javaTarget = commonsLibs.versions.app.build.kotlinJVMTarget.get()

kotlin { compilerOptions { jvmTarget.set(JvmTarget.fromTarget(javaTarget)) } }

java {
    sourceCompatibility = JavaVersion.toVersion(javaTarget)
    targetCompatibility = JavaVersion.toVersion(javaTarget)
}

// Photos of reference (FairScan) and the pages made from them, shared with the instrumented tests
// of
// :android (sous-étape 19: the same page on both apps), with the contract that compares them
kotlin.sourceSets.named("test") { kotlin.srcDir("src/reworkContract/kotlin") }

sourceSets.named("test") { resources.srcDir("src/fixtures") }

dependencies {
    api(libs.opencv.java)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.assertj)
}

// Bibliothèque native d'OpenCV pour les tests, sortie du jar d'openpnp dans build/ (au lieu de
// nu.pattern.OpenCV.loadLocally(), qui l'extrait dans /tmp) ; les tests la chargent par
// OpenCvTestLibrary
val openCvNativeDir = layout.buildDirectory.dir("opencv-native")
val openCvNativeEntry = "nu/pattern/opencv/linux/x86_64/libopencv_java490.so"
val extractOpenCvNative =
    tasks.register("extractOpenCvNative") {
        description = "Sort la bibliothèque native d'OpenCV (Linux x86-64) du jar d'openpnp."
        val runtime = configurations.named("testRuntimeClasspath")
        inputs.files(runtime)
        outputs.dir(openCvNativeDir)
        doLast {
            val jar = runtime.get().files.single { it.name.startsWith("opencv-") }
            val target =
                openCvNativeDir.get().file(openCvNativeEntry.substringAfterLast('/')).asFile
            target.parentFile.mkdirs()
            ZipFile(jar).use { zip ->
                zip.getInputStream(zip.getEntry(openCvNativeEntry)).use { input ->
                    target.outputStream().use { input.copyTo(it) }
                }
            }
        }
    }

tasks.test {
    dependsOn(extractOpenCvNative)
    // NOTES_RECORD_FIXTURES=1 records the pages of reference again (PageReworkFixturesTest)
    environment("NOTES_FIXTURES_DIR", file("src/fixtures").absolutePath)
    val library = openCvNativeDir.map { it.file(openCvNativeEntry.substringAfterLast('/')) }
    inputs.files(library)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf("-Dnotes.opencv.library=${library.get().asFile.absolutePath}")
        }
    )
}

ktfmt { kotlinLangStyle() }

// Utilisée par le hook .scripts/pre-commit (chemins relatifs à ce module)
tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(projectDir)
    include("**/*.kt")
    exclude("build/**")
}
