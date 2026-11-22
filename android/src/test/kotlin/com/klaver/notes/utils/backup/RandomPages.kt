package com.klaver.notes.utils.backup

import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageWord
import java.io.File
import kotlin.random.Random

/**
 * Random pages of a document for the tests of the backups, their files written in [images] and
 * [files]: photos with or without the page made from them, images kept as they are, imported PDFs,
 * texts read from the file shown or from an older one, read in part or not at all.
 */
internal fun randomPages(random: Random, images: File, files: File): List<NotePage> {
    fun name(extension: String) = "${random.nextLong().toULong()}.$extension"
    fun written(folder: File, extension: String): String =
        name(extension).also {
            File(folder, it).writeBytes(random.nextBytes(random.nextInt(1, 2000)))
        }
    fun text(source: String, pages: Int): PageTextRef {
        val origin = PageTextOrigin.entries.random(random)
        val content =
            PageTextFile(
                source = source,
                engine = listOf("tesseract", "pdf", "").random(random),
                languages = listOf("", "fra", "fra+eng").random(random),
                timestamp = random.nextLong(0, 4_102_444_800_000),
                pages =
                    List(pages) {
                        val words = List(random.nextInt(4)) { "mot${random.nextInt(1000)}" }
                        PageTextContent(
                            text = words.joinToString(" "),
                            origin = origin,
                            width = random.nextInt(3000),
                            height = random.nextInt(3000),
                            words =
                                words.mapIndexed { index, word ->
                                    PageWord(word, index * 50, 10, index * 50 + 40, 30, 22, 31)
                                },
                        )
                    },
            )
        val file = name(PageTextFile.EXTENSION)
        File(files, file).writeText(content.encode())
        // Read from the file shown, or from one that is gone (to read again)
        return PageTextRef(
            file,
            if (random.nextInt(4) == 0) name("jpg") else source,
            partial = pages > 1 && random.nextBoolean(),
        )
    }
    return List(random.nextInt(5)) {
        val id = List(32) { "0123456789abcdef".random(random) }.joinToString("")
        if (random.nextInt(4) == 0) {
            val pdf = written(files, "pdf")
            val count = random.nextInt(1, 6)
            NotePage(
                id = id,
                kind = NotePageKind.PDF,
                original = NoteFile(pdf, "scan ${random.nextInt(100)}.pdf", "application/pdf"),
                pageCount = count,
                text = if (random.nextBoolean()) text(pdf, count) else null,
            )
        } else {
            val original = written(images, "jpg")
            val processed = if (random.nextBoolean()) written(images, "jpg") else null
            NotePage(
                id = id,
                original = NoteFile(original, "IMG_${random.nextInt(10_000)}.jpg", "image/jpeg"),
                processed = processed,
                settings =
                    if (processed == null) null
                    else
                        PageSettings(
                            quad =
                                if (random.nextBoolean()) null
                                else
                                    PageQuad(
                                        PagePoint(random.nextDouble(), random.nextDouble()),
                                        PagePoint(random.nextDouble(), random.nextDouble()),
                                        PagePoint(random.nextDouble(), random.nextDouble()),
                                        PagePoint(random.nextDouble(), random.nextDouble()),
                                    ),
                            rotation = listOf(0, 90, 180, 270).random(random),
                            colorMode = (PageColorMode.entries + null).random(random),
                            autoColorMode = (PageColorMode.entries + null).random(random),
                            sourceWidth = random.nextInt(1, 5000),
                            sourceHeight = random.nextInt(1, 5000),
                            focalLength =
                                if (random.nextBoolean()) random.nextFloat() * 10 else null,
                        ),
                text = if (random.nextBoolean()) text(processed ?: original, 1) else null,
            )
        }
    }
}
