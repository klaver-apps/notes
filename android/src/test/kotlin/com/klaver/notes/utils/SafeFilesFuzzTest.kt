package com.klaver.notes.utils

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.util.zip.CRC32
import kotlin.random.Random
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** First seed and number of seeds of the trees (raised by the long runs, never committed). */
const val SF_FIRST = 10_000
const val SF_SEEDS = 60

/** First seed and number of seeds of the ZIP files. */
const val SZ_FIRST = 20_000
const val SZ_SEEDS = 150

/**
 * Fuzz of the walks of [SafeFiles.kt] (iteration 9, BUG-9-01, BUG-9-02) on random trees: files,
 * folders, symbolic links (absolute, relative, broken, in a loop, to the folder above, to the root,
 * to themselves, chains), rights taken away (folders that can't be read, entered or written, files
 * that can't be read), names with accents, CJK, emoji, spaces, dots, and very deep folders.
 *
 * Oracles, built from the model of the tree, never from the code under test:
 * - [deleteRecursivelyNoFollow]: nothing out of the root is ever touched (contents, rights, dates,
 *   targets of links); what the rights let delete is deleted, links included, the rest stays;
 *   `true` iff nothing is left;
 * - [copyRecursivelyNoFollow]: every real file reachable without a link is copied with its
 *   contents, no link is copied nor written through (in the destination too), the source is
 *   unchanged; an unreadable file or folder throws an [IOException]; the same files as Kotlin's
 *   [File.copyRecursively] for a tree without link;
 * - [listFilesRecursive]: exactly the entries reachable without a link, parents first;
 * - [extractAllNoLinks], [extractEntryNoLinks]: no link extracted, nothing written out of the
 *   folder (every variant of zip slip refused with a [ZipException]), every legitimate name
 *   (subfolders, Unicode, spaces, dots, backslashes, folder entries) extracted with its contents,
 *   twice in a row the same.
 *
 * The links never climb out of the folder of the test: an implementation that followed them would
 * only damage the test's own files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class SafeFilesFuzzTest {

    private lateinit var base: File
    private lateinit var outside: File

    @Before
    fun setUp() {
        base = Files.createTempDirectory("safe_files_fuzz_").toFile()
        outside = File(base, "outside")
    }

    @After
    fun tearDown() {
        unlock(base.toPath())
        deleteAll(base.toPath())
    }

    // ---------------------------------------------------------------- model of a tree

    private sealed class Node {
        abstract val name: String
    }

    private class FileNode(override val name: String, val content: ByteArray, val perms: String) :
        Node()

    private class DirNode(
        override val name: String,
        val perms: String,
        val children: MutableList<Node> = mutableListOf(),
    ) : Node()

    private class LinkNode(override val name: String, val target: String) : Node()

    private val names =
        listOf(
            "a",
            "b.txt",
            "Images",
            "image é.jpg",
            "日本語",
            "ファイル.pdf",
            "emoji 😀",
            "with space",
            " leading",
            "trailing ",
            ".hidden",
            "...",
            "..foo",
            "foo..",
            "a..b",
            "-dash",
            "#hash%25",
            "NotallyDatabase",
            "x\\y",
            "ü".repeat(40),
            "long" + "n".repeat(120),
        )

    private fun uniqueName(random: Random, taken: MutableSet<String>): String {
        while (true) {
            val name =
                names.random(random) + if (random.nextInt(3) == 0) "${random.nextInt(50)}" else ""
            if (taken.add(name)) return name
        }
    }

    private fun dirPerms(random: Random): String =
        when (random.nextInt(100)) {
            in 0 until 68 -> "rwx------"
            in 68 until 78 -> "r-x------"
            in 78 until 86 -> "---------"
            in 86 until 93 -> "-wx------"
            else -> "rw-------"
        }

    private fun filePerms(random: Random): String =
        when (random.nextInt(100)) {
            in 0 until 70 -> "rw-------"
            in 70 until 85 -> "---------"
            else -> "r--------"
        }

    /**
     * A random link target for a link in the folder [linkDir], [ups] times '..' under [base]: never
     * out of [base].
     */
    private fun linkTarget(random: Random, linkDir: File, ups: Int, root: File): String =
        when (random.nextInt(13)) {
            0 -> outside.absolutePath
            1 -> File(outside, "f0").absolutePath
            2 -> File(outside, "d0").absolutePath
            3 -> base.absolutePath
            4 -> root.absolutePath
            5 -> linkDir.absolutePath
            6 -> List(random.nextInt(1, ups + 1)) { ".." }.joinToString("/")
            7 -> List(ups) { ".." }.joinToString("/") + "/outside"
            8 -> "."
            9 -> File(outside, "missing").absolutePath
            10 -> "missing/nowhere"
            11 -> "../" + names.random(random)
            else -> names.random(random)
        }

    /** The entries of the folder [dir], [ups] times '..' under [base], [levels] more levels. */
    private fun generateDir(
        random: Random,
        dir: File,
        ups: Int,
        root: File,
        levels: Int,
    ): MutableList<Node> {
        val taken = mutableSetOf<String>()
        val count = if (levels <= 0) random.nextInt(0, 3) else random.nextInt(0, 6)
        return MutableList(count) {
            val name = uniqueName(random, taken)
            when (random.nextInt(10)) {
                in 0 until 4 ->
                    FileNode(name, random.nextBytes(random.nextInt(0, 64)), filePerms(random))
                in 4 until 7 ->
                    if (levels > 0) {
                        DirNode(
                            name,
                            dirPerms(random),
                            generateDir(random, File(dir, name), ups + 1, root, levels - 1),
                        )
                    } else {
                        FileNode(name, random.nextBytes(8), filePerms(random))
                    }
                else -> LinkNode(name, linkTarget(random, dir, ups, root))
            }
        }
    }

    /** A chain of [length] folders, deep down, with a file and a link at its end. */
    private fun deepChain(random: Random, length: Int, root: File): DirNode {
        val top = DirNode("deep", "rwx------")
        var current = top
        repeat(length) {
            val next = DirNode("d", if (random.nextInt(40) == 0) dirPerms(random) else "rwx------")
            current.children += next
            current = next
        }
        current.children += FileNode("end.txt", "end".toByteArray(), "rw-------")
        current.children += LinkNode("up", root.absolutePath)
        return top
    }

    private fun write(node: Node, parent: File) {
        val file = File(parent, node.name)
        when (node) {
            is FileNode -> {
                file.writeBytes(node.content)
                Files.setPosixFilePermissions(
                    file.toPath(),
                    PosixFilePermissions.fromString(node.perms),
                )
            }
            is DirNode -> {
                file.mkdir()
                node.children.forEach { write(it, file) }
                Files.setPosixFilePermissions(
                    file.toPath(),
                    PosixFilePermissions.fromString(node.perms),
                )
            }
            is LinkNode -> Files.createSymbolicLink(file.toPath(), Paths.get(node.target))
        }
    }

    /** A random tree out of the root, that must never change: with links of its own. */
    private fun writeOutside(random: Random) {
        outside.mkdirs()
        File(outside, "f0").writeText("the database")
        File(outside, "d0").mkdirs()
        repeat(random.nextInt(1, 5)) {
            File(outside, "d0/image$it.jpg").writeBytes(random.nextBytes(20))
        }
        File(outside, "d0/sub").mkdirs()
        File(outside, "d0/sub/file.pdf").writeText("pdf")
        Files.createSymbolicLink(File(outside, "d0/back").toPath(), outside.toPath())
        Files.createSymbolicLink(File(outside, "loop").toPath(), Paths.get("loop"))
        Files.setPosixFilePermissions(
            File(outside, "d0/sub/file.pdf").toPath(),
            PosixFilePermissions.fromString("r--------"),
        )
    }

    // ---------------------------------------------------------------- snapshots

    /** Every entry under [path] (itself included), never following links, with what defines it. */
    private fun snapshot(path: Path, withMeta: Boolean): Map<String, String> {
        val result = sortedMapOf<String, String>()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return result
        Files.walkFileTree(
            path,
            emptySet(),
            Int.MAX_VALUE,
            object : SimpleFileVisitor<Path>() {
                fun meta(p: Path, attrs: BasicFileAttributes): String =
                    if (!withMeta) ""
                    else {
                        val perms =
                            if (attrs.isSymbolicLink) ""
                            else PosixFilePermissions.toString(Files.getPosixFilePermissions(p))
                        " $perms ${attrs.lastModifiedTime().toMillis()}"
                    }

                override fun preVisitDirectory(
                    dir: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    result[path.relativize(dir).toString()] = "dir" + meta(dir, attrs)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    result[path.relativize(file).toString()] =
                        when {
                            attrs.isSymbolicLink -> "link -> ${Files.readSymbolicLink(file)}"
                            else -> "file ${Files.readAllBytes(file).contentHashCode()}"
                        } + meta(file, attrs)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    result[path.relativize(file).toString()] = "unreadable $exc"
                    return FileVisitResult.CONTINUE
                }
            },
        )
        return result
    }

    private fun expectedSnapshot(node: Node?, prefix: String, into: MutableMap<String, String>) {
        when (node) {
            null -> {}
            is FileNode -> into[prefix] = "file ${node.content.contentHashCode()}"
            is LinkNode -> into[prefix] = "link -> ${node.target}"
            is DirNode -> {
                into[prefix] = "dir"
                node.children.forEach {
                    expectedSnapshot(
                        it,
                        if (prefix.isEmpty()) it.name else "$prefix/${it.name}",
                        into,
                    )
                }
            }
        }
    }

    /** Gives back the rights to every folder under [path], never following links. */
    private fun unlock(path: Path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path)) return
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"))
            path.toFile().list()?.forEach { unlock(path.resolve(it)) }
        } else {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
        }
    }

    private fun deleteAll(path: Path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(
            path,
            emptySet(),
            Int.MAX_VALUE,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.delete(file)
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    Files.delete(dir)
                    return FileVisitResult.CONTINUE
                }
            },
        )
    }

    private fun clean() {
        unlock(base.toPath())
        base.listFiles()?.forEach { deleteAll(it.toPath()) }
    }

    // ---------------------------------------------------------------- expected results

    private fun Node.canEnter() = this is DirNode && perms[0] == 'r' && perms[2] == 'x'

    /** What is left of [node] after a deletion, its parent writable or not. */
    private fun expectDelete(node: Node, parentWritable: Boolean): Node? =
        when (node) {
            is FileNode,
            is LinkNode -> if (parentWritable) null else node
            is DirNode ->
                if (!node.canEnter()) {
                    // Its entries can't be listed, or not deleted: all stay
                    if (node.children.isEmpty() && parentWritable) null else node
                } else {
                    val kept = node.children.mapNotNull { expectDelete(it, node.perms[1] == 'w') }
                    if (kept.isEmpty() && parentWritable) null
                    else DirNode(node.name, node.perms, kept.toMutableList())
                }
        }

    /** Whether the copy of [node] can read everything it must copy. */
    private fun readable(node: Node): Boolean =
        when (node) {
            is FileNode -> node.perms[0] == 'r'
            is LinkNode -> true
            // Listed with 'r', each entry read with 'x'
            is DirNode ->
                node.perms[0] == 'r' &&
                    (node.children.isEmpty() ||
                        (node.perms[2] == 'x' && node.children.all { readable(it) }))
        }

    /** The entries [listFilesRecursive] gives, relative to the root, in no order. */
    private fun expectList(node: Node, prefix: String, into: MutableList<String>) {
        when (node) {
            is FileNode -> into += prefix
            is LinkNode -> {}
            is DirNode -> {
                // A folder that can't be opened is left out; its entries need it entered
                if (node.perms[0] != 'r') return
                into += prefix
                if (node.perms[2] != 'x') return
                node.children.forEach {
                    expectList(it, if (prefix.isEmpty()) it.name else "$prefix/${it.name}", into)
                }
            }
        }
    }

    private fun randomTree(random: Random, root: File): Node {
        val kind = random.nextInt(100)
        return when {
            kind < 4 -> LinkNode(root.name, outside.absolutePath)
            kind < 7 -> LinkNode(root.name, "missing")
            kind < 9 -> FileNode(root.name, random.nextBytes(10), "rw-------")
            else -> {
                val children = generateDir(random, root, 1, root, random.nextInt(0, 5))
                if (random.nextInt(8) == 0) {
                    children += deepChain(random, random.nextInt(20, 300), root)
                }
                DirNode(
                    root.name,
                    if (random.nextInt(10) == 0) dirPerms(random) else "rwx------",
                    children,
                )
            }
        }
    }

    // ---------------------------------------------------------------- tests

    @Test
    fun `deleting a random tree deletes what the rights allow, links themselves, nothing outside`() {
        val failures = mutableListOf<String>()
        var leftSome = 0
        for (seed in SF_FIRST until SF_FIRST + SF_SEEDS) {
            val random = Random(seed)
            clean()
            writeOutside(random)
            val root = File(base, "root")
            val tree = randomTree(random, root)
            write(tree, base)
            val outsideBefore = snapshot(outside.toPath(), withMeta = true)

            val deleted = root.deleteRecursivelyNoFollow()

            unlock(root.toPath())
            val left = expectDelete(tree, parentWritable = true)
            val expected = mutableMapOf<String, String>().also { expectedSnapshot(left, "", it) }
            val actual = snapshot(root.toPath(), withMeta = false)
            if (left != null) leftSome++
            if (actual != expected.toSortedMap()) {
                failures +=
                    "seed $seed: left ${actual.keys - expected.keys} not deleted, " +
                        "${expected.keys - actual.keys} deleted though not allowed"
            }
            if (deleted != (left == null)) failures += "seed $seed: returned $deleted, left $left"
            val outsideAfter = snapshot(outside.toPath(), withMeta = true)
            if (outsideAfter != outsideBefore) {
                failures +=
                    "seed $seed: outside changed: ${outsideBefore.entries - outsideAfter.entries}" +
                        " became ${outsideAfter.entries - outsideBefore.entries}"
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue("never a tree left in part: $leftSome", SF_SEEDS < 20 || leftSome > 0)
    }

    @Test
    fun `copying a random tree copies every real file and never a link, nothing outside`() {
        val failures = mutableListOf<String>()
        var threw = 0
        for (seed in SF_FIRST until SF_FIRST + SF_SEEDS) {
            val random = Random(seed + 1_000_000)
            clean()
            writeOutside(random)
            val source = File(base, "source")
            val tree =
                generateDir(random, source, 1, source, random.nextInt(0, 4)).let {
                    DirNode("source", "rwx------", it)
                }
            write(tree, base)
            // A destination that already holds links, to the outside, where the source has a file
            // or a folder (the copy must replace them, never write into their targets)
            val destination = File(base, "destination")
            val preLinks = mutableMapOf<String, String>()
            if (random.nextBoolean()) {
                destination.mkdirs()
                tree.children
                    .filter { it !is LinkNode }
                    .shuffled(random)
                    .take(2)
                    .forEach {
                        val target = if (random.nextBoolean()) outside else File(outside, "f0")
                        Files.createSymbolicLink(
                            File(destination, it.name).toPath(),
                            target.toPath(),
                        )
                        preLinks[it.name] = target.absolutePath
                    }
            }
            val sourceBefore =
                if (readable(tree)) snapshot(source.toPath(), withMeta = true) else null
            val outsideBefore = snapshot(outside.toPath(), withMeta = true)

            val error = runCatching {
                source.copyRecursivelyNoFollow(destination)
            }
                .exceptionOrNull()

            if (readable(tree)) {
                if (error != null) failures += "seed $seed: threw $error"
                // Every node but the links, which are left out
                fun expectCopy(node: Node): Node? =
                    when (node) {
                        is LinkNode -> null
                        is FileNode -> node
                        is DirNode ->
                            DirNode(
                                node.name,
                                node.perms,
                                node.children.mapNotNull { expectCopy(it) }.toMutableList(),
                            )
                    }
                val expected =
                    mutableMapOf<String, String>().also {
                        expectedSnapshot(expectCopy(tree), "", it)
                    }
                unlock(destination.toPath())
                val actual = snapshot(destination.toPath(), withMeta = false)
                if (actual != expected.toSortedMap()) {
                    failures +=
                        "seed $seed: copy missing ${expected.entries - actual.entries}, " +
                            "unexpected ${actual.entries - expected.entries}"
                }
                // The same as Kotlin's copy for a tree without link
                if (!tree.hasLink()) {
                    val kotlin = File(base, "kotlin-copy")
                    source.copyRecursively(kotlin)
                    val kotlinCopy = snapshot(kotlin.toPath(), withMeta = false)
                    if (preLinks.isEmpty() && kotlinCopy != actual) {
                        failures += "seed $seed: Kotlin's copy differs"
                    }
                }
            } else {
                threw++
                if (error !is IOException)
                    failures += "seed $seed: unreadable, no IOException: $error"
            }
            if (
                sourceBefore != null && snapshot(source.toPath(), withMeta = true) != sourceBefore
            ) {
                failures += "seed $seed: source changed"
            }
            if (snapshot(outside.toPath(), withMeta = true) != outsideBefore) {
                failures += "seed $seed: outside changed (written through a link)"
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue("never unreadable: $threw", SF_SEEDS < 20 || threw > 0)
    }

    private fun Node.hasLink(): Boolean =
        when (this) {
            is LinkNode -> true
            is FileNode -> false
            is DirNode -> children.any { it.hasLink() }
        }

    @Test
    fun `listing a random tree gives the entries reachable without a link, parents first`() {
        val failures = mutableListOf<String>()
        for (seed in SF_FIRST until SF_FIRST + SF_SEEDS) {
            val random = Random(seed + 2_000_000)
            clean()
            writeOutside(random)
            val root = File(base, "root")
            val tree = randomTree(random, root)
            write(tree, base)

            val listed = root.listFilesRecursive().map { it.toRelativeString(root) }

            val expected =
                if (tree is LinkNode) listOf()
                else mutableListOf<String>().also { expectList(tree, "", it) }
            if (listed.sorted() != expected.sorted()) {
                failures +=
                    "seed $seed: missing ${expected - listed.toSet()}, unexpected ${listed - expected.toSet()}"
            }
            listed.forEachIndexed { index, path ->
                val parent = File(path).parent ?: (if (path.isEmpty()) null else "")
                if (parent != null && listed.indexOf(parent) !in 0 until index) {
                    failures += "seed $seed: '$path' before its folder"
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    // ---------------------------------------------------------------- ZIP files

    private class Entry(
        val name: String,
        val content: ByteArray,
        /** External attributes, as written in the central directory. */
        val attributes: Int,
        val unix: Boolean,
    )

    /** A ZIP written by hand (stored entries), names and attributes exactly as given. */
    private fun writeZip(file: File, entries: List<Entry>) {
        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        fun ByteArrayOutputStream.le(value: Int, bytes: Int) {
            for (i in 0 until bytes) write((value ushr (8 * i)) and 0xFF)
        }
        for (entry in entries) {
            val name = entry.name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(entry.content) }.value.toInt()
            val offset = out.size()
            out.le(0x04034b50, 4)
            out.le(20, 2)
            out.le(0x0800, 2) // UTF-8 names
            out.le(0, 2) // stored
            out.le(0, 2)
            out.le(0x21, 2) // 1980-01-01
            out.le(crc, 4)
            out.le(entry.content.size, 4)
            out.le(entry.content.size, 4)
            out.le(name.size, 2)
            out.le(0, 2)
            out.write(name)
            out.write(entry.content)

            central.le(0x02014b50, 4)
            central.le(if (entry.unix) (3 shl 8) or 20 else 20, 2)
            central.le(20, 2)
            central.le(0x0800, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0x21, 2)
            central.le(crc, 4)
            central.le(entry.content.size, 4)
            central.le(entry.content.size, 4)
            central.le(name.size, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(0, 2)
            central.le(entry.attributes, 4)
            central.le(offset, 4)
            central.write(name)
        }
        val centralOffset = out.size()
        out.write(central.toByteArray())
        out.le(0x06054b50, 4)
        out.le(0, 2)
        out.le(0, 2)
        out.le(entries.size, 2)
        out.le(entries.size, 2)
        out.le(central.size(), 4)
        out.le(centralOffset, 4)
        out.le(0, 2)
        file.writeBytes(out.toByteArray())
    }

    private val fileAttributes =
        listOf(
            0x81A4 shl 16 to true, // -rw-r--r--, by zip4j or Info-ZIP on Linux, macOS
            0x8180 shl 16 to true, // -rw------- (the files of the app)
            (0x81A4 shl 16) or 0x8020 to false, // 7-Zip on Windows, Unix extension
            0x20 to false, // Windows, archive
            0x01 to false, // Windows, read only
            0 to false, // java.util.zip
        )

    private val LINK = (0xA1FF shl 16)
    private val DIRECTORY = (0x41ED shl 16) or 0x10

    /** Names that stay in the folder, whatever the separators. */
    private val legitNames =
        listOf(
            "a.txt",
            "NotallyDatabase",
            "Images/1234.jpg",
            "Files/sub/deep/file.pdf",
            "dir é/ü ö.txt",
            "with space/a b.txt",
            "日本/ファイル.txt",
            "emoji/😀.txt",
            "..foo",
            "foo..",
            "a..b/c",
            "...",
            "./x.txt",
            "a/./b.txt",
            "back\\slash.txt",
            "C:\\windows.txt",
            "/absolute/path.txt",
            "%2e%2e/x.txt",
            "..%2Fx.txt",
            "trailing dot./x.txt",
            "z".repeat(150) + ".txt",
        )

    /** Names out of the folder: every variant of zip slip. */
    private val slipNames =
        listOf(
            "../x.txt",
            "../../x.txt",
            "a/../../x.txt",
            "..\\x.txt",
            "a\\..\\..\\x.txt",
            "./../x.txt",
            "dir/../../../x.txt",
            "..",
            "../",
            "a/b/../../../x.txt",
            "..\\..\\..\\x.txt",
            "a/..\\..\\x.txt",
            "Images/../../outside/f0",
        )

    /** The path zip4j writes [name] to under [output] (its separators and its ':\' replaced). */
    private fun effective(output: File, name: String): File =
        File(output, name.replace(":\\", "_").replace(Regex("[/\\\\]"), "/"))

    private fun stays(output: File, name: String): Boolean {
        val root = output.canonicalPath
        return listOf(File(output, name), effective(output, name)).all {
            val path = it.canonicalPath
            path.startsWith(root + File.separator)
        }
    }

    @Test
    fun `extracting random ZIP files never writes out of the folder nor a link, and extracts every legitimate name`() {
        val failures = mutableListOf<String>()
        var refused = 0
        var accepted = 0
        for (seed in SZ_FIRST until SZ_FIRST + SZ_SEEDS) {
            val random = Random(seed)
            clean()
            writeOutside(random)
            // Deep enough that no name climbs out of the folder of the test
            val output = File(base, "output/w1/w2/work").apply { mkdirs() }
            val entries = mutableListOf<Entry>()
            val effectivePaths = mutableSetOf<String>()
            repeat(random.nextInt(1, 10)) {
                val kind = random.nextInt(100)
                val content = "entry $it of $seed".toByteArray()
                when {
                    kind < 10 ->
                        entries +=
                            Entry(
                                "link$it",
                                listOf("../../outside", outside.absolutePath, "../..")
                                    .random(random)
                                    .toByteArray(),
                                LINK,
                                true,
                            )
                    kind < 18 -> {
                        val dir = listOf("Images/", "Files/", "dir é/", "sub/deep/").random(random)
                        entries += Entry(dir, ByteArray(0), DIRECTORY, true)
                    }
                    kind < 30 ->
                        entries +=
                            Entry(
                                slipNames.random(random),
                                content,
                                fileAttributes.random(random).first,
                                true,
                            )
                    else -> {
                        val name = legitNames.random(random)
                        // One file per path, and never a file where another one needs a folder
                        val path = effective(output, name).canonicalPath
                        if (
                            effectivePaths.none {
                                it == path || it.startsWith("$path/") || path.startsWith("$it/")
                            }
                        ) {
                            effectivePaths += path
                            val (attributes, unix) = fileAttributes.random(random)
                            entries += Entry(name, content, attributes, unix)
                        }
                    }
                }
            }
            val zip = File(base, "zip$seed.zip")
            writeZip(zip, entries)
            val outsideBefore = snapshot(outside.toPath(), withMeta = true)
            val files = entries.filter { it.attributes != LINK && !it.name.endsWith("/") }
            val slip = entries.filter { it.attributes != LINK }.any { !stays(output, it.name) }

            val error = runCatching { ZipFile(zip).extractAllNoLinks(output) }.exceptionOrNull()

            val links =
                snapshot(base.toPath(), withMeta = false)
                    .filterValues { it.startsWith("link") }
                    .keys
                    .filterNot { it.startsWith("outside") }
            if (links.isNotEmpty()) failures += "seed $seed: links extracted $links"
            if (snapshot(outside.toPath(), withMeta = true) != outsideBefore) {
                failures += "seed $seed: outside changed"
            }
            val outOfFolder =
                snapshot(base.toPath(), withMeta = false).keys.filterNot {
                    it in setOf("", "output", "output/w1", "output/w1/w2", zip.name) ||
                        it.startsWith("outside") ||
                        it == "output/w1/w2/work" ||
                        it.startsWith("output/w1/w2/work/")
                }
            if (outOfFolder.isNotEmpty())
                failures += "seed $seed: written out of the folder: $outOfFolder"
            if (slip) {
                refused++
                if (error !is ZipException) failures += "seed $seed: zip slip not refused: $error"
            } else {
                accepted++
                if (error != null) {
                    failures +=
                        "seed $seed: legitimate ZIP refused: $error ${entries.map { it.name }}"
                } else {
                    for (entry in files) {
                        val extracted = effective(output, entry.name)
                        if (
                            !Files.isRegularFile(extracted.toPath(), LinkOption.NOFOLLOW_LINKS) ||
                                !extracted.readBytes().contentEquals(entry.content)
                        ) {
                            failures += "seed $seed: '${entry.name}' not extracted"
                        }
                    }
                    for (entry in entries.filter { it.attributes == LINK }) {
                        val there = File(output, entry.name)
                        if (Files.exists(there.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                            failures += "seed $seed: link '${entry.name}' extracted"
                        }
                    }
                    // Idempotent: extracted again, the same
                    val first = snapshot(output.toPath(), withMeta = false)
                    val again = runCatching {
                        ZipFile(zip).extractAllNoLinks(output)
                    }
                        .exceptionOrNull()
                    if (again != null || snapshot(output.toPath(), withMeta = false) != first) {
                        failures += "seed $seed: extracted twice differs: $again"
                    }
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue(
            "$refused refused, $accepted accepted",
            SZ_SEEDS < 20 || (refused > 0 && accepted > 0),
        )
    }

    @Test
    fun `extracting one random entry refuses links, folders and every way out, never writes through a link`() {
        val failures = mutableListOf<String>()
        for (seed in SZ_FIRST until SZ_FIRST + SZ_SEEDS) {
            val random = Random(seed + 1_000_000)
            clean()
            writeOutside(random)
            val output = File(base, "output/w1/w2/Images").apply { mkdirs() }
            val content = "image of $seed".toByteArray()
            val kind = random.nextInt(100)
            val (attributes, unix) =
                when {
                    kind < 15 -> LINK to true
                    kind < 25 -> DIRECTORY to true
                    else -> fileAttributes.random(random)
                }
            val entryName =
                (if (attributes == DIRECTORY) "Images/dir/"
                else "Images/" + legitNames.random(random))
            writeZip(File(base, "one.zip"), listOf(Entry(entryName, content, attributes, unix)))
            val newName =
                when (random.nextInt(10)) {
                    0 -> slipNames.random(random)
                    1 -> "sub/" + "${random.nextLong().toULong()}.jpg"
                    else -> "${random.nextLong().toULong()}.jpg"
                }
            // Sometimes a link already where the entry goes, to a file or a folder out of it
            val preLink = random.nextInt(4) == 0 && stays(output, newName)
            if (preLink) {
                val at = File(output, newName)
                at.parentFile!!.mkdirs()
                Files.createSymbolicLink(at.toPath(), File(outside, "f0").toPath())
            }
            val preFolderLink = !preLink && newName.startsWith("sub/") && random.nextBoolean()
            if (preFolderLink) {
                Files.createSymbolicLink(File(output, "sub").toPath(), File(outside, "d0").toPath())
            }
            val outsideBefore = snapshot(outside.toPath(), withMeta = true)

            val result = runCatching {
                ZipFile(File(base, "one.zip")).extractEntryNoLinks(entryName, output, newName)
            }

            if (snapshot(outside.toPath(), withMeta = true) != outsideBefore) {
                failures +=
                    "seed $seed: outside changed ($entryName → $newName, link $preLink $preFolderLink)"
            }
            val shouldWork =
                attributes != LINK &&
                    attributes != DIRECTORY &&
                    stays(output, newName) &&
                    !preFolderLink
            val extracted = result.getOrNull()
            if (shouldWork) {
                if (
                    extracted == null ||
                        !Files.isRegularFile(extracted.toPath(), LinkOption.NOFOLLOW_LINKS) ||
                        !extracted.readBytes().contentEquals(content)
                ) {
                    failures +=
                        "seed $seed: '$entryName' → '$newName' not extracted: ${result.exceptionOrNull()}"
                }
            } else if (result.exceptionOrNull() !is ZipException) {
                failures += "seed $seed: '$entryName' → '$newName' not refused: $result"
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
