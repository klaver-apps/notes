import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.util.zip.ZipFile
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Image processing of the documents, shared by the Android app and the Linux app (D19): the
// imageprocessing module of FairScan v2.4.0 (commit 1f0fce5), copied once, FairScan's headers kept.
// Pure JVM, on the Java API of OpenCV: never any Android code nor computer code here.
//
// OpenCV: this module compiles against the openpnp jar (Java API and native libraries of all the
// systems). :android excludes it and takes OpenCV Android; :desktop keeps it and loads the Linux
// native library from a file (OpenCvNative), never extracted into /tmp.
//
// PDF of a document (sous-étape 14): src/pdfbox/ (the writer) and src/pdfboxTest/ (its tests, its
// fixtures) are not compiled here: :android compiles them on pdfbox-android, :desktop on Apache
// PDFBox (aliases of the PDFBox classes in each app, documentpdf/PdfBoxLibrary.kt). What does not
// depend on PDFBox (images, sizes, text layer) is here, in com.klaver.notes.scancore.pdf.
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

// Native library of OpenCV for the tests, taken out of the openpnp jar into build/ (instead of
// nu.pattern.OpenCV.loadLocally(), which extracts it into /tmp); the tests load it through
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

// Used by the .scripts/pre-commit hook (paths relative to this module)
tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(projectDir)
    include("**/*.kt")
    exclude("build/**")
}
