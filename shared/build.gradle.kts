import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Code shared by the Android app (:android) and the Linux app (:desktop): models, exchange format,
// merge logic (following sous-étapes).
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    alias(commonsLibs.plugins.kotlinSerialization)
    alias(libs.plugins.ktfmt)
}

val javaTarget = JvmTarget.fromTarget(commonsLibs.versions.app.build.kotlinJVMTarget.get())

kotlin {
    android {
        namespace = "com.klaver.notes.shared"
        compileSdk = commonsLibs.versions.app.build.compileSDKVersion.get().toInt()
        minSdk = commonsLibs.versions.app.build.minimumSDK.get().toInt()
        compilerOptions { jvmTarget.set(javaTarget) }
        withHostTest {}
    }

    jvm { compilerOptions { jvmTarget.set(javaTarget) } }

    sourceSets {
        // JSON of the models and of the messages of the synchronisation, part of the API
        commonMain.dependencies { api(libs.kotlinx.serialization) }
        commonTest.dependencies { implementation(kotlin("test")) }

        // Code written against the JDK (sockets, TLS, java.security), the same for Android and
        // the desktop: the transport of the synchronisation. Kotlin has no source set shared by
        // a JVM target and an Android target only, so both targets compile the same folder.
        val jvmCommonMain = "src/jvmCommonMain/kotlin"
        val jvmCommonTest = "src/jvmCommonTest/kotlin"
        jvmMain {
            kotlin.srcDir(jvmCommonMain)
            dependencies { jvmCommonLibraries() }
        }
        androidMain {
            kotlin.srcDir(jvmCommonMain)
            dependencies { jvmCommonLibraries() }
        }
        jvmTest { kotlin.srcDir(jvmCommonTest) }
        getByName("androidHostTest") { kotlin.srcDir(jvmCommonTest) }
    }
}

// Libraries of the JVM used by the code of jvmCommonMain: the reading of Markdown and of HTML that
// the imports and the exports of both apps share (com.klaver.notes.shared.text).
fun org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler.jvmCommonLibraries() {
    implementation(libs.bundles.commonmark)
    implementation(libs.jsoup)
}

ktfmt { kotlinLangStyle() }

// The tests of the transport under load (TransportReview22Test) keep all the processors busy for
// half a minute, for each of the two targets. Run at the same time as the tests of the apps
// (org.gradle.parallel), they slow down tests that depend on time. In a command that also runs
// those of the apps, the tests of :shared therefore wait for them to finish (sous-étape 25).
tasks.withType<Test>().configureEach { mustRunAfter(":android:testDebugUnitTest", ":desktop:test") }

// Used by the .scripts/pre-commit hook (paths relative to this module)
tasks.register<KtfmtFormatTask>("ktfmtPrecommit") {
    source = project.fileTree(projectDir)
    include("**/*.kt")
    exclude("build/**")
}
