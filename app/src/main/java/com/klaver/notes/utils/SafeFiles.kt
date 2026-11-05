package com.klaver.notes.utils

import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.UnzipParameters

/*
 * Files and folders of the app that can hold symbolic links: a ZIP can hold links (an entry with
 * the Unix attributes of a link, its target as its content), and zip4j extracts them as links by
 * default, to any target. Kotlin's walks ([File.deleteRecursively], [File.copyRecursively],
 * [File.walkTopDown]) follow a link to a folder: deleting a working folder that held a link to the
 * attachments deleted every attachment (BUG-9-01, BUG-9-02).
 *
 * So, in the whole app: no link is ever extracted from a ZIP ([extractAllNoLinks],
 * [extractEntryNoLinks]), each entry extracted must stay in its folder (canonical path, zip slip),
 * and no recursive walk ever follows a link ([deleteRecursivelyNoFollow], [copyRecursivelyNoFollow],
 * [listFilesRecursive]): a link is deleted itself, never its target.
 */

private const val TAG = "SafeFiles"

/** Whether this path is a symbolic link itself (whatever its target, even missing). */
fun File.isSymbolicLink(): Boolean = Files.isSymbolicLink(toPath())

/**
 * When this file was last modified: for a symbolic link, the link itself, never its target
 * ([File.lastModified] follows links). 0 if it doesn't exist.
 */
fun File.lastModifiedNoFollow(): Long =
    try {
        Files.getLastModifiedTime(toPath(), LinkOption.NOFOLLOW_LINKS).toMillis()
    } catch (e: IOException) {
        0L
    }

/**
 * Deletes this file or folder with everything it holds, never following a symbolic link: a link (to
 * a folder, to a file, broken, or part of a loop) is deleted itself, its target is never touched.
 * Kotlin's [File.deleteRecursively] follows a link to a folder, and deletes what the folder holds,
 * wherever it is (BUG-9-01, BUG-9-02).
 *
 * Goes on after a file it can't delete, like [File.deleteRecursively].
 *
 * @return whether nothing is left of it (also when there was nothing)
 */
fun File.deleteRecursivelyNoFollow(): Boolean {
    val root = toPath()
    if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return true
    try {
        // No FileVisitOption.FOLLOW_LINKS: a link is visited as a file (visitFile), never entered
        Files.walkFileTree(
            root,
            emptySet(),
            Int.MAX_VALUE,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    deleteQuietly(file)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    // A folder that can't be read: deleted if empty
                    deleteQuietly(file)
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    deleteQuietly(dir)
                    return FileVisitResult.CONTINUE
                }
            },
        )
    } catch (e: IOException) {
        Log.w(TAG, "Deleting '$this' failed", e)
    }
    return !Files.exists(root, LinkOption.NOFOLLOW_LINKS)
}

/** Deletes [path] itself: a link, never its target ([Files.delete] never follows links). */
private fun deleteQuietly(path: Path) {
    try {
        Files.deleteIfExists(path)
    } catch (e: IOException) {
        Log.w(TAG, "Deleting '$path' failed", e)
    }
}

/**
 * Copies this folder and everything it holds into [target], replacing the files already there,
 * never following a symbolic link: a link is left out, the file or folder it names is never read.
 * Kotlin's [File.copyRecursively] copies what a link names (any file of the app), and loops on a
 * link to a folder above it.
 *
 * @throws IOException if a file can't be copied
 */
fun File.copyRecursivelyNoFollow(target: File) {
    val source = toPath()
    val destination = target.toPath()
    Files.walkFileTree(
        source,
        emptySet(),
        Int.MAX_VALUE,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(
                dir: Path,
                attrs: BasicFileAttributes,
            ): FileVisitResult {
                val copy = destination.resolve(source.relativize(dir).toString())
                if (Files.isSymbolicLink(copy)) Files.delete(copy)
                Files.createDirectories(copy)
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (attrs.isRegularFile) {
                    // REPLACE_EXISTING replaces a link there itself, never writes into its target
                    Files.copy(
                        file,
                        destination.resolve(source.relativize(file).toString()),
                        StandardCopyOption.REPLACE_EXISTING,
                        LinkOption.NOFOLLOW_LINKS,
                    )
                } else {
                    Log.w(TAG, "Not copying '$file': not a file (symbolic link)")
                }
                return FileVisitResult.CONTINUE
            }
        },
    )
}

/**
 * This file or folder and everything it holds accepted by [filter], parents before their children,
 * without the symbolic links nor what they name.
 */
fun File.listFilesRecursive(filter: ((File) -> Boolean)? = null): List<File> {
    val files = mutableListOf<File>()
    if (!Files.exists(toPath(), LinkOption.NOFOLLOW_LINKS) || isSymbolicLink()) return files
    Files.walkFileTree(
        toPath(),
        emptySet(),
        Int.MAX_VALUE,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(
                dir: Path,
                attrs: BasicFileAttributes,
            ): FileVisitResult {
                add(dir.toFile())
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isSymbolicLink) add(file.toFile())
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                Log.w(TAG, "Can't read '$file'", exc)
                return FileVisitResult.CONTINUE
            }

            private fun add(file: File) {
                if (filter?.invoke(file) != false) files.add(file)
            }
        },
    )
    return files
}

/**
 * Whether this entry is a symbolic link, as zip4j tells it (the type in the Unix attributes; also
 * the devices, never written by any app).
 */
val FileHeader.isSymbolicLink: Boolean
    get() {
        val attributes = externalFileAttributes ?: return false
        return attributes.size >= 4 && (attributes[3].toInt() and 0x20) != 0
    }

/** zip4j extracts the links by default. */
private fun noLinks() = UnzipParameters().apply { isExtractSymbolicLinks = false }

/**
 * Extracts every entry of this ZIP into [outputDir], except the symbolic links (left out), each
 * entry checked to stay in [outputDir] first.
 *
 * @throws ZipException if the ZIP can't be read, or an entry would be written out of [outputDir]
 */
fun ZipFile.extractAllNoLinks(outputDir: File) {
    fileHeaders.forEach { header ->
        if (header.isSymbolicLink) {
            Log.w(TAG, "Not extracting '${header.fileName}' of '$file': a symbolic link")
        } else {
            extractSafely(header, outputDir, null)
        }
    }
}

/**
 * Extracts the entry [entryName] of this ZIP into [outputDir], under [newFileName].
 *
 * @return the file extracted
 * @throws ZipException if the entry is missing, is not a file (a symbolic link), or would be
 *   written out of [outputDir]
 */
fun ZipFile.extractEntryNoLinks(entryName: String, outputDir: File, newFileName: String): File {
    val header = getFileHeader(entryName) ?: throw ZipException("No entry '$entryName' in '$file'")
    if (header.isSymbolicLink || header.isDirectory) {
        throw ZipException("Entry '$entryName' of '$file' is not a file (symbolic link)")
    }
    val extracted = extractSafely(header, outputDir, newFileName)
    if (!Files.isRegularFile(extracted.toPath(), LinkOption.NOFOLLOW_LINKS)) {
        throw ZipException("Entry '$entryName' of '$file' not extracted to a file")
    }
    return extracted
}

private fun ZipFile.extractSafely(header: FileHeader, outputDir: File, newFileName: String?): File {
    val target = File(outputDir, newFileName ?: header.fileName)
    val root = outputDir.canonicalPath
    val path = target.canonicalPath
    if (path != root && !path.startsWith(root + File.separator)) {
        throw ZipException("Entry '${header.fileName}' of '$file' is out of '$outputDir'")
    }
    // Written over a link there, the entry would be written into the link's target
    if (target.isSymbolicLink()) Files.delete(target.toPath())
    extractFile(header, outputDir.path, newFileName, noLinks())
    return target
}
