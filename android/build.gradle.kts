@file:OptIn(ExperimentalRoborazziApi::class)

import com.android.build.gradle.internal.tasks.factory.dependsOn
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.configuration2.PropertiesConfiguration
import org.apache.commons.configuration2.io.FileHandler
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(commonsLibs.plugins.android)
    alias(commonsLibs.plugins.parcelize)
    alias(commonsLibs.plugins.ksp)
    alias(libs.plugins.firebase.testlab)
    alias(libs.plugins.ktfmt)
    alias(commonsLibs.plugins.kotlinSerialization)
    alias(libs.plugins.translations.converter)
    alias(libs.plugins.auto.translation)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.koin.compiler)
    // Compose for the screens of the documents and the scan only (archive/document-scanning, D18)
    alias(commonsLibs.plugins.compose.compiler)
}

android {
    namespace = "com.klaver.notes"
    compileSdk = commonsLibs.versions.app.build.compileSDKVersion.get().toInt()
    ndkVersion = libs.versions.ndk.get()
    defaultConfig {
        applicationId = "com.klaver.notes"
        minSdk = commonsLibs.versions.app.build.minimumSDK.get().toInt()
        targetSdk = commonsLibs.versions.app.build.targetSDK.get().toInt()
        versionCode = project.findProperty("app.versionCode").toString().toInt()
        versionName = project.findProperty("app.versionName").toString()
        androidResources {
            localeFilters +=
                listOf(
                    "en",
                    "ar",
                    "ca",
                    "cs",
                    "da",
                    "de",
                    "el",
                    "es",
                    "fr",
                    "hu",
                    "in",
                    "it",
                    "ja",
                    "my",
                    "nb",
                    "nl",
                    "nn",
                    "pl",
                    "pt-rBR",
                    "pt-rPT",
                    "ro",
                    "ru",
                    "sk",
                    "sv",
                    "tl",
                    "tr",
                    "uk",
                    "vi",
                    "zh-rCN",
                    "zh-rTW",
                )
        }
        vectorDrawables.generatedDensities?.clear()
        ndk {
            debugSymbolLevel = "FULL"
            // 64-bit ARM phones only (archive/document-scanning, D26): the native libraries of the
            // scan (LiteRT, Tesseract, OpenCV) are heavy. Robolectric and the JVM tests are not
            // concerned; the x86_64 emulator is no longer supported
            abiFilters += "arm64-v8a"
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        testOptions {
            animationsDisabled = true
            execution = "ANDROIDX_TEST_ORCHESTRATOR"
        }
    }

    signingConfigs {
        if (providers.gradleProperty("RELEASE_STORE_FILE").isPresent) {
            create("release") {
                storeFile = file(providers.gradleProperty("RELEASE_STORE_FILE").get())
                storePassword = providers.gradleProperty("RELEASE_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("RELEASE_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug { versionNameSuffix = "-DEBUG" }
        release {
            isCrunchPngs = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-BETA"
            resValue("string", "app_name", "Notes BETA")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        dataBinding = true
        buildConfig = true
        resValues = true
        compose = true
    }

    // PDF of a document (archive/document-scanning, sous-étape 14): one writer for both apps,
    // compiled
    // here over pdfbox-android (scan-core/src/pdfbox/, aliases in documentpdf/PdfBoxLibrary.kt),
    // with its tests, the same as those of the PC, run by Robolectric and on the Pixel 7 (aliases
    // of the tests in src/pdfboxTest/, the fixtures as assets of the instrumented tests)
    sourceSets {
        getByName("main") {
            kotlin.srcDir("../scan-core/src/pdfbox/kotlin")
            // The crop of a page, the same on the PC (sous-étape 19): over Compose, so compiled
            // by each app, as the PDF
            kotlin.srcDir("../scan-core/src/crop/kotlin")
        }
        getByName("test") {
            kotlin.srcDir("../scan-core/src/pdfboxTest/kotlin")
            kotlin.srcDir("src/pdfboxTest/kotlin")
            kotlin.srcDir("../scan-core/src/cropTest/kotlin")
        }
        getByName("androidTest") {
            kotlin.srcDir("../scan-core/src/pdfboxTest/kotlin")
            kotlin.srcDir("src/pdfboxTest/kotlin")
            assets.srcDir("../scan-core/src/pdfboxTest/assets")
            // Photos of reference and pages made from them on the computer (sous-étape 19): the
            // same pages on both apps, compared by PageReworkDeviceTest
            kotlin.srcDir("../scan-core/src/reworkContract/kotlin")
            assets.srcDir("../scan-core/src/fixtures")
        }
    }

    packaging {
        resources.excludes +=
            listOf(
                "DebugProbesKt.bin",
                "META-INF/**.version",
                "kotlin/**.kotlin_builtins",
                "kotlin-tooling-metadata.json",
            )
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric on SDK 36 (minSdk of Commons) reads the internal file descriptors of the JDK
        unitTests.all {
            // An editor opened under Robolectric stays in memory until the end of the JVM (about
            // 9 MB, see docs/agent/documents-scan.md, sous-étape 10): the suite exceeded Gradle's
            // default 512 MB heap, then 1 GB with the tests of conformity to the mockup (21d:
            // OutOfMemoryError of RestoreImportKilledTest). The pages not drawn in the images of
            // the full suite came from the blocked Compose dispatcher (ComposeUiDispatcherTest)
            it.maxHeapSize = "1536m"
            // The modules of the APK, for CreditsModulesTest (each one is in the credits)
            it.jvmArgumentProviders.add(runtimeModules("debugRuntimeClasspath"))
            it.jvmArgs(
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
            )
        }
    }
}

androidComponents {
    onVariants { variant ->
        val versionName = project.findProperty("app.versionName").toString()
        variant.outputs.forEach { output -> output.outputFileName.set("Notes-$versionName.apk") }

        val variantName = variant.name
        val variantCapitalized = variantName.replaceFirstChar { it.uppercase() }
        val buildTypeName = variant.buildType ?: variantName

        if (buildTypeName == "release" || buildTypeName == "beta") {
            fun copyMapping(suffix: String) {
                val mappingFile =
                    layout.buildDirectory
                        .file("outputs/mapping/$buildTypeName/mapping.txt")
                        .get()
                        .asFile
                if (mappingFile.exists()) {
                    val target =
                        File(project.projectDir, "obfuscation/mapping-$buildTypeName-$suffix.txt")
                    target.parentFile.mkdirs()
                    mappingFile.copyTo(target, overwrite = true)
                    println("Copied mapping to: ${target.absolutePath}")
                }
            }

            tasks
                .matching { it.name == "assemble$variantCapitalized" }
                .configureEach { doLast { copyMapping("apk") } }

            tasks
                .matching { it.name == "bundle$variantCapitalized" }
                .configureEach { doLast { copyMapping("bundle") } }

            if (buildTypeName == "release") {
                tasks
                    .matching { it.name == "bundle$variantCapitalized" }
                    .configureEach {
                        doLast {
                            val nativeLibsDir =
                                layout.buildDirectory
                                    .file(
                                        "intermediates/merged_native_libs/$buildTypeName/merge${variantCapitalized}NativeLibs/out/lib"
                                    )
                                    .get()
                                    .asFile

                            if (!nativeLibsDir.exists()) {
                                println("No native debug symbols found in $nativeLibsDir")
                                return@doLast
                            }
                            val outputZip =
                                File(
                                    project.projectDir,
                                    "obfuscation/$buildTypeName-debug-symbols.zip",
                                )
                            outputZip.parentFile.mkdirs()
                            ZipOutputStream(outputZip.outputStream()).use { zipOut ->
                                nativeLibsDir.walkTopDown().forEach { file ->
                                    if (file.isFile) {
                                        val relativePath =
                                            nativeLibsDir
                                                .toPath()
                                                .relativize(file.toPath())
                                                .toString()
                                        zipOut.putNextEntry(ZipEntry(relativePath))
                                        file.inputStream().use { it.copyTo(zipOut) }
                                        zipOut.closeEntry()
                                    }
                                }
                            }
                            println("Native debug symbols zipped to: ${outputZip.absolutePath}")
                        }
                    }
            }
        }
    }
}

/**
 * Files of the documents and the scan embedded in the APK (archive/document-scanning, D30):
 * downloaded at build time over HTTPS, kept in a cache outside of the repository and of `build/`
 * (shared by the checkouts, it survives `clean`), checked by SHA-256. The network only serves the
 * first build; a file whose SHA-256 differs fails the build. Each entry: path in the assets, URL,
 * SHA-256.
 */
abstract class DownloadVerifiedFilesTask : DefaultTask() {
    /** "assetPath url sha256" */
    @get:Input abstract val downloads: ListProperty<String>

    @get:Internal abstract val cacheDirectory: DirectoryProperty

    @get:Internal abstract val offline: Property<Boolean>

    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun download() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        downloads.get().forEach { entry ->
            val (path, url, sha256) = entry.split(" ")
            require(url.startsWith("https://")) { "Not an HTTPS URL: $url" }
            val name = path.substringAfterLast('/')
            // The cache is keyed by the SHA-256: a new version of a file never reads an old one
            val cached = cacheDirectory.get().file("$sha256/$name").asFile
            if (!cached.isFile || sha256Of(cached) != sha256) {
                cached.delete()
                if (offline.get()) {
                    throw GradleException(
                        "$name is not in the cache (${cached.parent}) and Gradle is offline"
                    )
                }
                logger.lifecycle("Downloading $name from $url")
                cached.parentFile.mkdirs()
                val partial = File(cached.parentFile, "$name.part")
                URI(url).toURL().openStream().use { input ->
                    partial.outputStream().use { input.copyTo(it) }
                }
                val actual = sha256Of(partial)
                if (actual != sha256) {
                    partial.delete()
                    partial.parentFile.delete() // only when empty
                    throw GradleException(
                        "SHA-256 of $name downloaded from $url is $actual, expected $sha256"
                    )
                }
                check(partial.renameTo(cached)) { "Cannot move $partial to $cached" }
            }
            cached.copyTo(File(output, path), overwrite = true)
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val downloadScanAssets =
    tasks.register<DownloadVerifiedFilesTask>("downloadScanAssets") {
        group = "build"
        description = "Downloads the segmentation model and the OCR languages embedded in the APK."
        downloads.set(
            listOf(
                // Segmentation model of FairScan, release v1.2.0 (GPL-3.0, as Notes)
                "fairscan-segmentation-model.tflite " +
                    "https://github.com/pynicolas/fairscan-segmentation-model/releases/download/" +
                    "v1.2.0/fairscan-segmentation-model.tflite " +
                    "96e14d7e610dd0c27b768b228fbc553b4ec119ebe68f3a3594029a25400691d2",
                // OCR languages French and English, tessdata_fast (Apache-2.0) at a pinned commit
                "tessdata/fra.traineddata " +
                    "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/" +
                    "87416418657359cb625c412a48b6e1d6d41c29bd/fra.traineddata " +
                    "ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca",
                "tessdata/eng.traineddata " +
                    "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/" +
                    "87416418657359cb625c412a48b6e1d6d41c29bd/eng.traineddata " +
                    "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
            )
        )
        cacheDirectory.set(File(gradle.gradleUserHomeDir, "notes-build-downloads"))
        offline.set(gradle.startParameter.isOffline)
        outputDirectory.set(layout.buildDirectory.dir("generated/scanAssets"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            downloadScanAssets,
            DownloadVerifiedFilesTask::outputDirectory,
        )
    }
}

/**
 * `-Dnotes.runtimeModules=group:artifact,…`: the Maven modules of the [configuration] (the APK),
 * read when the tests start. CreditsModulesTest checks that the credits of `:shared` cover them.
 */
fun runtimeModules(configuration: String) = CommandLineArgumentProvider {
    val modules =
        configurations
            .getByName(configuration)
            .incoming
            .resolutionResult
            .allComponents
            .mapNotNull { it.id as? ModuleComponentIdentifier }
            .map { "${it.group}:${it.module}" }
            .distinct()
            .sorted()
    listOf("-Dnotes.runtimeModules=" + modules.joinToString(","))
}

/**
 * The texts of the screen "Credits and licenses" (sous-étape 20b of archive/document-scanning), in
 * the assets under `credits/`: the licenses and notices of `shared/credits/`, the GPL v3 from the
 * `LICENSE.md` of the repository. The same texts as the Linux app (desktop/build.gradle.kts).
 */
abstract class CreditTextsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val texts: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val appLicense: RegularFileProperty

    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        val credits = File(output, "credits")
        texts.get().asFile.copyRecursively(credits)
        appLicense.get().asFile.copyTo(File(credits, "licenses/GPL-3.0.txt"))
    }
}

val creditTexts =
    tasks.register<CreditTextsTask>("creditTexts") {
        texts.set(rootProject.layout.projectDirectory.dir("shared/credits"))
        appLicense.set(rootProject.layout.projectDirectory.file("LICENSE.md"))
        outputDirectory.set(layout.buildDirectory.dir("generated/creditTexts"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            creditTexts,
            CreditTextsTask::outputDirectory,
        )
    }
}

ksp {
    arg("room.generateKotlin", "true")
    arg("room.schemaLocation", "$projectDir/schemas")
}

ktfmt { kotlinLangStyle() }

autoTranslate {
    provider = deepL { authKey = providers.gradleProperty("DEEPL_API_KEY") }
    translateStringsXml { enabled = true }
    translateFastlane {
        enabled = false
        targetLanguages = setOf("de-DE", "ru-RU")
    }
}

firebaseTestLab {
    val serviceAccountPath = System.getenv("GOOGLE_APPLICATION_CREDENTIALS")
    if (!serviceAccountPath.isNullOrEmpty()) {
        serviceAccountCredentials.set(file(serviceAccountPath))
    }
    managedDevices {
        create("galaxyA06") {
            device = "a06"
            apiLevel = 35
        }

        create("pixel5") {
            device = "redfin"
            apiLevel = 30
        }

        create("pixel10ProXL") {
            device = "mustang"
            apiLevel = 36
        }

        create("mediumPhone") {
            device = "MediumPhone.arm"
            apiLevel = 28
        }
    }
    testOptions {
        fixture { grantedPermissions = "all" }

        execution { maxTestReruns = 2 }
    }
}

//
// tasks.named<Task>("assembleDebugAndroidTest") {
//    doLast {
//        logger.lifecycle("Task ${name} finished assembling!")
//    }
// }

// Access internal AGP tasks with their explicit type
// tasks.named<PackageAndroidArtifact>("packageDebugAndroidTest") {
//    doLast {
//        // Strongly typed access to task properties
//        val apkFolder = outputDirectory.get().asFile
//        logger.lifecycle("Packaging APKs into: ${apkFolder.absolutePath}")
//    }
// }

tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(rootDir)
    include("**/*.kt")
}

tasks.register<Copy>("installLocalGitHooks") {
    val scriptsDir = File(rootProject.rootDir, ".scripts/")
    val hooksDir = File(rootProject.rootDir, ".git/hooks")
    from(scriptsDir) { include("pre-commit", "pre-commit.bat") }
    into(hooksDir)
    inputs.files(file("${scriptsDir}/pre-commit"), file("${scriptsDir}/pre-commit.bat"))
    outputs.dir(hooksDir)
    filePermissions { unix(509) }
    // If this throws permission denied:
    // chmod +rwx ./.git/hooks/pre-commit*
}

tasks.preBuild.dependsOn(tasks.exportTranslationsToExcel)

// In a git worktree (.git is a file), the hooks are those of the main checkout: nothing to install
if (File(rootProject.rootDir, ".git").isDirectory) {
    tasks.preBuild.dependsOn(tasks.named("installLocalGitHooks"))
}

tasks.register("generateChangelogs") {
    doLast {
        val githubToken = providers.gradleProperty("CHANGELOG_GITHUB_TOKEN").orNull

        val command =
            mutableListOf(
                "bash",
                rootProject.file("generate-changelogs.sh").absolutePath,
                "v${project.findProperty("app.lastVersionName")}",
                rootProject.file("CHANGELOG.md").absolutePath,
            )
        if (!githubToken.isNullOrEmpty()) {
            command.add(githubToken)
        } else {
            println(
                "CHANGELOG_GITHUB_TOKEN not found, which limits the allowed amount of Github API calls"
            )
        }

        // Execute and stream directly to the terminal console
        val process =
            ProcessBuilder(command)
                .directory(rootProject.rootDir)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start()

        val exitCode = process.waitFor()
        if (exitCode != 0) {
            throw GradleException("Changelog generation script failed with exit code $exitCode")
        }

        // Update gradle.properties
        val config = PropertiesConfiguration()
        val fileHandler =
            FileHandler(config).apply {
                file = rootProject.file("gradle.properties")
                load()
            }
        val currentVersionName = config.getProperty("app.versionName")?.toString() ?: ""
        config.setProperty("app.lastVersionName", currentVersionName)
        fileHandler.save()
        println("Updated app.lastVersionName to $currentVersionName")
    }
}

afterEvaluate {
    tasks.named("bundleRelease").configure { dependsOn(tasks.named("testReleaseUnitTest")) }
    tasks.named("assembleRelease").configure {
        dependsOn(tasks.named("testReleaseUnitTest"))
        finalizedBy(tasks.named("generateChangelogs"))
    }
}

// With updatePublishedScreenshots or checkPublishedScreenshots (root build.gradle.kts), the unit
// tests (and so recordRoborazziDebug, verifyRoborazziDebug) run the README images only
if (
    gradle.startParameter.taskNames.any {
        it.substringAfterLast(':').endsWith("PublishedScreenshots")
    }
) {
    tasks.withType<Test>().configureEach {
        filter.includeTestsMatching("*.ReadmeScreenshotTests")
        afterSuite(
            KotlinClosure2<TestDescriptor, TestResult, Unit>({ suite, result ->
                if (suite.parent == null && result.failedTestCount > 0) {
                    logger.error(
                        "Images publiées (README) pas à jour : lancer ./gradlew " +
                            "updatePublishedScreenshots, les regarder, puis les committer " +
                            "(docs/agent/documentation-site.md)."
                    )
                }
            })
        )
    }
}

roborazzi {
    // Directory for reference images
    outputDir.set(file("src/screenshots"))
    compare { outputDir.set(file("build/outputs/screenshots_comparison")) }
}

dependencies {
    // Code shared with the Linux app (Kotlin Multiplatform module)
    implementation(project(":shared"))
    implementation(libs.klaver.commons)
    implementation(libs.androidx.documentfile)
    implementation(libs.bundles.navigation)
    implementation(libs.androidx.preference)
    ksp(libs.androidx.room.compiler)
    implementation(libs.bundles.room)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.work)
    implementation(libs.androidx.viewpager2)
    implementation(commonsLibs.androidx.biometric.ktx)
    implementation(libs.customactivityoncrash)
    implementation(libs.subsampling.scale.image.view)
    implementation(libs.glide)
    implementation(libs.swipe.drawer)
    implementation(commonsLibs.material)
    implementation(libs.jsr305)
    implementation(libs.fastscroll)
    implementation(libs.zip4j)
    implementation(libs.sqlcipher)
    implementation(libs.kotlinx.serialization)
    implementation(libs.jsoup)
    implementation(libs.prettytime)
    implementation(libs.simple.xml) { exclude(group = "xpp3", module = "xpp3") }
    implementation(libs.bundles.commonmark)
    implementation("com.github.luben:zstd-jni:${libs.versions.zstd.get()}@aar")

    // Documents and scan (archive/document-scanning): Compose on the Ardoise theme of Commons, and
    // the
    // libraries taken from FairScan
    implementation(commonsLibs.bundles.compose)
    implementation(commonsLibs.bundles.lifecycle)
    debugImplementation(commonsLibs.bundles.compose.preview)
    implementation(libs.bundles.camerax)
    implementation(libs.bundles.litert)
    implementation(libs.pdfbox.android) {
        // Encryption of PDFs is not needed (smaller APK, as FairScan)
        exclude(group = "org.bouncycastle")
    }
    implementation(libs.tesseract4android)
    implementation(libs.reorderable)
    implementation(libs.zoomable)
    // Image processing of the documents, shared with the Linux app (sous-étape 03): without the
    // OpenCV jar of openpnp (natives of the desktop systems), with OpenCV Android instead
    implementation(project(":scan-core")) { exclude(group = "org.openpnp", module = "opencv") }
    implementation(libs.opencv.android)

    // Koin
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.workmanager)

    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.espresso.contrib)
    androidTestImplementation(libs.androidx.test.espresso.intents)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)

    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.core.testing)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.mockk)
    testImplementation(libs.junit)
    testImplementation(libs.assertj)
    testImplementation(libs.json)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.zstd.jni.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.espresso.contrib)
    testImplementation(libs.koin.test)
    testImplementation(libs.koin.test.junit4)
    testImplementation(libs.androidx.work.testing)
}

// Safeguards of the tracking of Commons (BuildConfig.COMMONS_REV, checkCommonsClean, tagCommons)
apply(from = "../../commons/gradle/klaver-app.gradle")
