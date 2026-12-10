package com.klaver.notes.shared.credits

/** The app that holds a component: the screens "Credits and licenses" list only their own. */
enum class CreditApp {
    ANDROID,
    DESKTOP,
}

/**
 * A license of a component. Its full text is the file `licenses/<id>.txt` of `shared/credits/` (the
 * one of the GPL v3 is `LICENSE.md` of the repository, copied there by the builds); a license
 * without text has no [id] file ([hasText]).
 */
enum class CreditLicense(val id: String, val title: String, val hasText: Boolean = true) {
    GPL_3_0("GPL-3.0", "GNU General Public License v3.0"),
    GPL_2_0_CLASSPATH(
        "GPL-2.0-with-classpath-exception",
        "GNU General Public License v2.0 with the Classpath Exception",
    ),
    APACHE_2_0("Apache-2.0", "Apache License 2.0"),
    MIT("MIT", "MIT License"),
    BSD_2_CLAUSE("BSD-2-Clause", "BSD 2-Clause License"),
    BSD_3_CLAUSE("BSD-3-Clause", "BSD 3-Clause License"),
    OFL_1_1("OFL-1.1", "SIL Open Font License 1.1"),
    LIBPNG_2_0("libpng-2.0", "PNG Reference Library License v2"),
    IJG("IJG", "Independent JPEG Group License"),
    CC0_1_0("CC0-1.0", "Creative Commons Zero v1.0 Universal"),
    PUBLIC_DOMAIN("public-domain", "Public domain", hasText = false),
}

/**
 * A component that Notes took or uses: code, model, font, icons, library.
 *
 * [modules]: the Maven modules it covers, as prefixes of `group:artifact` (the tests of both apps
 * check that every module of their build is covered by a component of their app). [hasNotice]: its
 * notice is the file `notices/<id>.txt` of `shared/credits/` (the NOTICE of a component under the
 * Apache License, the license file with the copyright lines of a BSD or MIT one).
 */
data class CreditedComponent(
    val id: String,
    val name: String,
    val author: String,
    val url: String,
    val licenses: List<CreditLicense>,
    val apps: Set<CreditApp>,
    val modules: List<String> = emptyList(),
    val hasNotice: Boolean = false,
)

/**
 * The credits of both apps, the one source of their screens "Credits and licenses" and of the
 * section "Components" of `CONTRIBUTORS.md` (`CreditsTest` checks that it agrees). A new dependency
 * is added here, with its license, and the notice file it needs.
 */
object Credits {
    /**
     * The address of the public sources of Notes (GPL v3 §6), the one a reader can open. The
     * screens show a "Source code" row with it; with an empty address they would show none.
     */
    const val SOURCE_URL = "https://github.com/klaver-apps/notes"

    /** The license of Notes. */
    val license = CreditLicense.GPL_3_0

    /** The folder of the texts in the assets (Android) and the resources (Linux app). */
    const val TEXTS_FOLDER = "credits"

    fun licensePath(license: CreditLicense): String? =
        if (license.hasText) "$TEXTS_FOLDER/licenses/${license.id}.txt" else null

    fun noticePath(component: CreditedComponent): String? =
        if (component.hasNotice) "$TEXTS_FOLDER/notices/${component.id}.txt" else null

    /** The components of [app], in the order of [components]. */
    fun of(app: CreditApp): List<CreditedComponent> = components.filter { app in it.apps }

    /**
     * The Maven modules (`group:artifact`) of the build of [app] that no component of [app] covers
     * ([CreditedComponent.modules]): each one is a dependency missing from the credits.
     */
    fun uncovered(app: CreditApp, modules: Collection<String>): List<String> =
        modules.filter { module ->
            of(app).none { c -> c.modules.any(module::startsWith) }
        }

    /**
     * The prefixes of [CreditedComponent.modules] of [app] that no module of its build has: a
     * component left in the credits once its library is gone, or a prefix with a typo. A component
     * of both apps may have prefixes of the other app only (OpenCV of OpenPnP on the PC): it is
     * only reported when none of its prefixes is in the build of [app].
     */
    fun unused(app: CreditApp, modules: Collection<String>): List<String> =
        of(app).flatMap { c ->
            val missing = c.modules.filter { prefix -> modules.none { it.startsWith(prefix) } }
            if (c.apps == setOf(app) || missing.size == c.modules.size) missing else emptyList()
        }

    private val BOTH = setOf(CreditApp.ANDROID, CreditApp.DESKTOP)
    private val ANDROID = setOf(CreditApp.ANDROID)
    private val DESKTOP = setOf(CreditApp.DESKTOP)
    private val GPL3 = listOf(CreditLicense.GPL_3_0)
    private val APACHE = listOf(CreditLicense.APACHE_2_0)

    val components: List<CreditedComponent> =
        listOf(
            // Where Notes comes from
            CreditedComponent(
                "notallyx",
                "NotallyX",
                "Crustack",
                "https://github.com/Crustack/NotallyX",
                GPL3,
                BOTH,
            ),
            CreditedComponent(
                "notally",
                "Notally",
                "OmGodse",
                "https://github.com/OmGodse/Notally",
                GPL3,
                BOTH,
            ),
            CreditedComponent(
                "fossify-commons",
                "Fossify Commons",
                "Fossify",
                "https://github.com/FossifyOrg/Commons",
                GPL3,
                BOTH,
            ),
            CreditedComponent(
                "fairscan",
                "FairScan 2.4.0 (commit 1f0fce5)",
                "Pierre-Yves Nicolas and the FairScan contributors",
                "https://github.com/pynicolas/FairScan",
                GPL3,
                BOTH,
            ),
            CreditedComponent(
                "fairscan-segmentation-model",
                "FairScan segmentation model v1.2.0",
                "Pierre-Yves Nicolas",
                "https://github.com/pynicolas/fairscan-segmentation-model",
                GPL3,
                ANDROID,
            ),
            CreditedComponent(
                "tessdata-fast",
                "tessdata_fast (languages of the text recognition)",
                "Tesseract OCR",
                "https://github.com/tesseract-ocr/tessdata_fast",
                APACHE,
                ANDROID,
            ),
            CreditedComponent(
                "tesseract-glyphless-font",
                "TesseractGlyphLessFont (text layer of the PDFs)",
                "Tesseract OCR",
                "https://github.com/tesseract-ocr/tesseract",
                APACHE,
                BOTH,
            ),
            CreditedComponent(
                "figtree",
                "Figtree",
                "The Figtree Project Authors",
                "https://github.com/erikdkennedy/figtree",
                listOf(CreditLicense.OFL_1_1),
                BOTH,
                hasNotice = true,
            ),
            CreditedComponent(
                "material-symbols",
                "Material Symbols",
                "Google",
                "https://github.com/google/material-design-icons",
                APACHE,
                BOTH,
            ),
            // Documents and scan
            CreditedComponent(
                "opencv",
                "OpenCV 4.12 (Android), 4.9 packaged by OpenPnP (Linux app)",
                "OpenCV team",
                "https://opencv.org",
                APACHE,
                BOTH,
                modules = listOf("org.opencv:", "org.openpnp:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "litert",
                "LiteRT",
                "Google",
                "https://github.com/google-ai-edge/LiteRT",
                APACHE,
                ANDROID,
                modules = listOf("com.google.ai.edge.litert:", "com.google.android.odml:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "tesseract4android",
                "Tesseract4Android",
                "Adaptech s.r.o., Robert Pösel",
                "https://github.com/adaptech-cz/Tesseract4Android",
                APACHE,
                ANDROID,
                modules = listOf("cz.adaptech.tesseract4android:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "tesseract",
                "Tesseract OCR 5.5 (in Tesseract4Android)",
                "The Tesseract OCR contributors",
                "https://github.com/tesseract-ocr/tesseract",
                APACHE,
                ANDROID,
            ),
            CreditedComponent(
                "leptonica",
                "Leptonica 1.85 (in Tesseract4Android)",
                "Dan Bloomberg",
                "http://www.leptonica.org",
                listOf(CreditLicense.BSD_2_CLAUSE),
                ANDROID,
                hasNotice = true,
            ),
            CreditedComponent(
                "libpng",
                "libpng 1.6 (in Tesseract4Android)",
                "The PNG Reference Library Authors",
                "http://www.libpng.org/pub/png/libpng.html",
                listOf(CreditLicense.LIBPNG_2_0),
                ANDROID,
            ),
            CreditedComponent(
                "libjpeg",
                "libjpeg 9f (in Tesseract4Android)",
                "Independent JPEG Group",
                "https://www.ijg.org",
                listOf(CreditLicense.IJG),
                ANDROID,
                hasNotice = true,
            ),
            CreditedComponent(
                "pdfbox-android",
                "PdfBox-Android",
                "Tom Roush",
                "https://github.com/TomRoush/PdfBox-Android",
                APACHE,
                ANDROID,
                modules = listOf("com.tom-roush:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "apache-pdfbox",
                "Apache PDFBox and FontBox",
                "The Apache Software Foundation",
                "https://pdfbox.apache.org",
                APACHE,
                DESKTOP,
                modules = listOf("org.apache.pdfbox:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "commons-logging",
                "Apache Commons Logging",
                "The Apache Software Foundation",
                "https://commons.apache.org/proper/commons-logging/",
                APACHE,
                DESKTOP,
                modules = listOf("commons-logging:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "reorderable",
                "Reorderable",
                "Calvin Liang",
                "https://github.com/Calvin-LL/Reorderable",
                APACHE,
                ANDROID,
                modules = listOf("sh.calvin.reorderable:"),
            ),
            CreditedComponent(
                "zoomable",
                "Zoomable",
                "usuiat",
                "https://github.com/usuiat/Zoomable",
                APACHE,
                ANDROID,
                modules = listOf("net.engawapg.lib:"),
            ),
            // Platforms and frameworks
            CreditedComponent(
                "androidx",
                "AndroidX (Jetpack): Room, WorkManager, Navigation, CameraX, Compose, Media3…",
                "The Android Open Source Project",
                "https://developer.android.com/jetpack/androidx",
                APACHE,
                BOTH,
                modules = listOf("androidx.", "com.android.support:"),
            ),
            CreditedComponent(
                "material-components",
                "Material Components for Android",
                "Google",
                "https://github.com/material-components/material-components-android",
                APACHE,
                ANDROID,
                modules = listOf("com.google.android.material:"),
            ),
            CreditedComponent(
                "kotlin",
                "Kotlin and kotlinx (coroutines, serialization, collections, datetime, atomicfu)",
                "JetBrains",
                "https://kotlinlang.org",
                APACHE,
                BOTH,
                modules =
                    listOf(
                        "org.jetbrains.kotlin:",
                        "org.jetbrains.kotlinx:",
                        "org.jetbrains:annotations",
                    ),
            ),
            CreditedComponent(
                "compose-multiplatform",
                "Compose Multiplatform and Skiko",
                "JetBrains",
                "https://github.com/JetBrains/compose-multiplatform",
                APACHE,
                BOTH,
                modules =
                    listOf(
                        "org.jetbrains.compose.",
                        "org.jetbrains.androidx.",
                        "org.jetbrains.skiko:",
                        "org.jetbrains.runtime:",
                    ),
            ),
            CreditedComponent(
                "skia",
                "Skia (in Skiko)",
                "Google",
                "https://skia.org",
                listOf(CreditLicense.BSD_3_CLAUSE),
                DESKTOP,
                hasNotice = true,
            ),
            CreditedComponent(
                "jbr",
                "JetBrains Runtime (OpenJDK)",
                "JetBrains, Oracle and the OpenJDK contributors",
                "https://github.com/JetBrains/JetBrainsRuntime",
                listOf(CreditLicense.GPL_2_0_CLASSPATH),
                DESKTOP,
                hasNotice = true,
            ),
            CreditedComponent(
                "koin",
                "Koin",
                "Kotzilla and the Koin contributors",
                "https://insert-koin.io",
                APACHE,
                ANDROID,
                modules = listOf("io.insert-koin:"),
            ),
            CreditedComponent(
                "google-java",
                "Guava, Dagger, Tink, Gson, FlatBuffers, AutoValue, Error Prone and J2ObjC annotations",
                "Google",
                "https://github.com/google",
                APACHE,
                ANDROID,
                modules =
                    listOf(
                        "com.google.guava:",
                        "com.google.dagger:",
                        "com.google.crypto.tink:",
                        "com.google.code.gson:",
                        "com.google.flatbuffers:",
                        "com.google.auto.value:",
                        "com.google.errorprone:",
                        "com.google.j2objc:",
                    ),
            ),
            CreditedComponent(
                "jsr305",
                "JSR 305 annotations",
                "FindBugs",
                "https://code.google.com/archive/p/jsr-305/",
                APACHE,
                ANDROID,
                modules = listOf("com.google.code.findbugs:"),
            ),
            CreditedComponent(
                "jspecify",
                "JSpecify",
                "The JSpecify Authors",
                "https://jspecify.dev",
                APACHE,
                BOTH,
                modules = listOf("org.jspecify:"),
            ),
            CreditedComponent(
                "checker-qual",
                "Checker Framework qualifiers",
                "The Checker Framework developers",
                "https://checkerframework.org",
                listOf(CreditLicense.MIT),
                ANDROID,
                modules = listOf("org.checkerframework:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "inject",
                "Jakarta Dependency Injection and javax.inject",
                "Eclipse Foundation, the JSR-330 Expert Group",
                "https://github.com/jakartaee/inject",
                APACHE,
                ANDROID,
                modules = listOf("jakarta.inject:", "javax.inject:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "stately",
                "Stately",
                "Touchlab",
                "https://github.com/touchlab/Stately",
                APACHE,
                ANDROID,
                modules = listOf("co.touchlab:"),
            ),
            CreditedComponent(
                "rxjava",
                "RxJava and RxAndroid",
                "The RxJava and RxAndroid contributors",
                "https://github.com/ReactiveX/RxJava",
                APACHE,
                ANDROID,
                modules = listOf("io.reactivex:", "io.reactivex.rxjava2:"),
            ),
            CreditedComponent(
                "reactive-streams",
                "Reactive Streams",
                "The Reactive Streams contributors",
                "https://www.reactive-streams.org",
                listOf(CreditLicense.CC0_1_0),
                ANDROID,
                modules = listOf("org.reactivestreams:"),
            ),
            // Data, files and texts
            CreditedComponent(
                "sqlcipher",
                "SQLCipher for Android",
                "Zetetic LLC",
                "https://www.zetetic.net/sqlcipher/",
                listOf(CreditLicense.BSD_3_CLAUSE),
                ANDROID,
                modules = listOf("net.zetetic:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "sqlite-jdbc",
                "SQLite JDBC (Willena's build, with SQLite3 Multiple Ciphers)",
                "Taro L. Saito, Willena and the sqlite-jdbc contributors",
                "https://github.com/Willena/sqlite-jdbc-crypt",
                listOf(CreditLicense.APACHE_2_0, CreditLicense.BSD_2_CLAUSE),
                DESKTOP,
                modules = listOf("io.github.willena:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "sqlite3mc",
                "SQLite3 Multiple Ciphers (in SQLite JDBC)",
                "Ulrich Telle",
                "https://github.com/utelle/SQLite3MultipleCiphers",
                listOf(CreditLicense.MIT),
                DESKTOP,
                hasNotice = true,
            ),
            CreditedComponent(
                "sqlite",
                "SQLite (in SQLCipher and SQLite JDBC)",
                "D. Richard Hipp and the SQLite developers",
                "https://sqlite.org",
                listOf(CreditLicense.PUBLIC_DOMAIN),
                BOTH,
            ),
            CreditedComponent(
                "zip4j",
                "Zip4j",
                "Srikanth Reddy Lingala",
                "https://github.com/srikanth-lingala/zip4j",
                APACHE,
                BOTH,
                modules = listOf("net.lingala.zip4j:"),
            ),
            CreditedComponent(
                "zstd-jni",
                "zstd-jni (Zstandard)",
                "Luben Karavelov, Meta Platforms",
                "https://github.com/luben/zstd-jni",
                listOf(CreditLicense.BSD_2_CLAUSE, CreditLicense.BSD_3_CLAUSE),
                ANDROID,
                modules = listOf("com.github.luben:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "jsoup",
                "jsoup",
                "Jonathan Hedley",
                "https://jsoup.org",
                listOf(CreditLicense.MIT),
                BOTH,
                modules = listOf("org.jsoup:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "commonmark",
                "commonmark-java",
                "Atlassian, Robin Stocker",
                "https://github.com/commonmark/commonmark-java",
                listOf(CreditLicense.BSD_2_CLAUSE),
                BOTH,
                modules = listOf("org.commonmark:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "simple-xml",
                "Simple XML and the StAX API",
                "Niall Gallagher, Codehaus",
                "https://simple.sourceforge.net",
                APACHE,
                ANDROID,
                modules = listOf("org.simpleframework:", "stax:"),
            ),
            CreditedComponent(
                "jackson-core",
                "Jackson Core",
                "FasterXML",
                "https://github.com/FasterXML/jackson-core",
                APACHE,
                ANDROID,
                modules = listOf("com.fasterxml.jackson"),
                hasNotice = true,
            ),
            CreditedComponent(
                "freemarker",
                "Apache FreeMarker",
                "The Apache Software Foundation",
                "https://freemarker.apache.org",
                APACHE,
                ANDROID,
                modules = listOf("org.freemarker:"),
            ),
            CreditedComponent(
                "ez-vcard",
                "ez-vcard and vinnie",
                "Michael Angstadt",
                "https://github.com/mangstadt/ez-vcard",
                listOf(CreditLicense.BSD_2_CLAUSE, CreditLicense.MIT, CreditLicense.APACHE_2_0),
                ANDROID,
                modules = listOf("com.googlecode.ez-vcard:", "com.github.mangstadt:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "joda-time",
                "Joda-Time",
                "Joda.org",
                "https://www.joda.org/joda-time/",
                APACHE,
                ANDROID,
                modules = listOf("joda-time:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "prettytime",
                "PrettyTime",
                "OCPsoft",
                "https://github.com/ocpsoft/prettytime",
                APACHE,
                ANDROID,
                modules = listOf("org.ocpsoft.prettytime:"),
            ),
            // Views and images
            CreditedComponent(
                "glide",
                "Glide",
                "Google, the Glide authors",
                "https://github.com/bumptech/glide",
                listOf(CreditLicense.BSD_2_CLAUSE, CreditLicense.APACHE_2_0, CreditLicense.MIT),
                ANDROID,
                modules = listOf("com.github.bumptech.glide:"),
                hasNotice = true,
            ),
            CreditedComponent(
                "subsampling-scale-image-view",
                "Subsampling Scale Image View",
                "David Morrissey",
                "https://github.com/davemorrissey/subsampling-scale-image-view",
                APACHE,
                ANDROID,
                modules = listOf("com.davemorrissey.labs:"),
            ),
            CreditedComponent(
                "swipe-drawer",
                "SwipeDrawer",
                "Leaqi",
                "https://github.com/Leaqi/SwipeDrawer",
                APACHE,
                ANDROID,
                modules = listOf("cn.Leaqi:"),
            ),
            CreditedComponent(
                "android-fast-scroll",
                "AndroidFastScroll",
                "Hai Zhang",
                "https://github.com/zhanghai/AndroidFastScroll",
                APACHE,
                ANDROID,
                modules = listOf("me.zhanghai.android.fastscroll:"),
            ),
            CreditedComponent(
                "recyclerview-fastscroller",
                "RecyclerView-FastScroller",
                "FutureMind, Tibor Kaputa",
                "https://github.com/tibbi/RecyclerView-FastScroller",
                APACHE,
                ANDROID,
                modules = listOf("com.github.tibbi:RecyclerView-FastScroller"),
            ),
            CreditedComponent(
                "rtl-viewpager",
                "RtlViewPager",
                "Diego Gómez Olvera, Naveen Singh",
                "https://github.com/naveensingh/rtl-viewpager",
                APACHE,
                ANDROID,
                modules = listOf("com.github.naveensingh:"),
            ),
            CreditedComponent(
                "pattern-lock-view",
                "PatternLockView",
                "Aritra Roy",
                "https://github.com/aritraroy/PatternLockView",
                APACHE,
                ANDROID,
                modules = listOf("com.github.aritraroy"),
            ),
            CreditedComponent(
                "reprint",
                "Reprint",
                "AJ Alt, Tibor Kaputa",
                "https://github.com/tibbi/reprint",
                APACHE,
                ANDROID,
                modules = listOf("com.github.tibbi:reprint", "com.github.tibbi.reprint:"),
            ),
            CreditedComponent(
                "customactivityoncrash",
                "CustomActivityOnCrash",
                "Eduard Ereza Martínez",
                "https://github.com/Ereza/CustomActivityOnCrash",
                APACHE,
                ANDROID,
                modules = listOf("cat.ereza:"),
            ),
        )
}
