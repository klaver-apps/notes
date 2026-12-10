package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.model.pdfImportText
import com.klaver.notes.shared.sync.AttachmentKind
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.sin

/**
 * A set of notes for the trials and the tests of the interface: every kind of note the app knows
 * (text with formatting, lists with subtasks, pinned, coloured, labelled, archived, deleted,
 * hidden, with images, files, a recording, reminders), with made-up content. Always the same notes,
 * identities, dates and files: an image of the interface made from it doesn't change.
 *
 * - In a test: `SampleData.fill(storage)`.
 * - In the app: the launch option `--sample-data` fills an empty data folder at startup (never the
 *   data folder of the user).
 */
object SampleData {
    /** The "now" the dates of the notes are counted from: 2026-11-10 09:00 UTC. */
    const val NOW = 1_794_301_200_000L

    const val LABEL_WORK = "Travail"
    const val LABEL_SHOPPING = "Courses"
    const val LABEL_TRAVEL = "Voyage"
    const val LABEL_IDEAS = "Idées"
    const val LABEL_HOME = "Maison/Jardin"
    const val LABEL_UNUSED = "À trier"

    /** The labels, the first of the list first; identities `…1b01` and following. */
    val labels: List<String> =
        listOf(LABEL_WORK, LABEL_SHOPPING, LABEL_TRAVEL, LABEL_IDEAS, LABEL_HOME, LABEL_UNUSED)

    /** A file of an attachment of the set: its content is made by [content]. */
    class SampleFile(val kind: AttachmentKind, val name: String, val content: () -> ByteArray)

    const val IMAGE_BEACH = "00000000-0000-4000-8000-000000000001.png"
    const val IMAGE_MAP = "00000000-0000-4000-8000-000000000002.png"
    const val IMAGE_PHOTO = "00000000-0000-4000-8000-000000000003.jpg"
    const val IMAGE_HIDDEN = "00000000-0000-4000-8000-000000000004.png"
    const val FILE_TEXT = "00000000-0000-4000-8000-000000000011.txt"
    const val FILE_PDF = "00000000-0000-4000-8000-000000000012.pdf"
    const val AUDIO_MEMO = "00000000-0000-4000-8000-000000000021.wav"

    // The files of the documents (sous-étape 17 of archive/document-scanning): photos of pages and
    // the pages made of them, an imported PDF, the texts read from them
    const val PAGE_LEASE_1 = "00000000-0000-4000-8000-000000000031.jpg"
    const val PAGE_LEASE_1_DONE = "00000000-0000-4000-8000-000000000032.jpg"
    const val PAGE_LEASE_2 = "00000000-0000-4000-8000-000000000033.jpg"
    const val PAGE_LEASE_2_DONE = "00000000-0000-4000-8000-000000000034.jpg"
    const val TEXT_LEASE_1 = "00000000-0000-4000-8000-000000000035.json"
    const val TEXT_LEASE_2 = "00000000-0000-4000-8000-000000000036.json"
    const val PDF_INSURANCE = "00000000-0000-4000-8000-000000000041.pdf"
    const val TEXT_INSURANCE = "00000000-0000-4000-8000-000000000042.json"
    const val PAGE_INSURANCE = "00000000-0000-4000-8000-000000000043.jpg"
    const val PAGE_INSURANCE_DONE = "00000000-0000-4000-8000-000000000044.jpg"
    const val PAGE_HEALTH = "00000000-0000-4000-8000-000000000051.jpg"
    const val PAGE_HEALTH_DONE = "00000000-0000-4000-8000-000000000052.jpg"

    /** The text read from the pages of the lease (made up), one text a page. */
    val LEASE_TEXTS =
        listOf(
            "Contrat de location d'un appartement. Entre les soussignés, le bailleur et le " +
                "locataire, il a été convenu ce qui suit.",
            "Dépôt de garantie : 1 200 euros, rendu à la sortie après l'état des lieux.",
        )

    /** The text of the pages of the imported PDF (made up): its third page has none. */
    val INSURANCE_TEXTS =
        listOf("Conditions generales Article 1 Objet du contrat", "Article 4 Exclusions", "")

    val files: List<SampleFile> =
        listOf(
            SampleFile(AttachmentKind.IMAGE, IMAGE_BEACH) {
                png(640, 420, Color(0x3F, 0x8E, 0xC4), Color(0xF4, 0xD9, 0x9A))
            },
            SampleFile(AttachmentKind.IMAGE, IMAGE_MAP) {
                png(480, 480, Color(0x7B, 0xB6, 0x6E), Color(0xE8, 0xF1, 0xD8))
            },
            SampleFile(AttachmentKind.IMAGE, IMAGE_PHOTO) {
                image(800, 520, Color(0xC2, 0x5B, 0x4A), Color(0x2B, 0x2D, 0x42), "jpg")
            },
            SampleFile(AttachmentKind.IMAGE, IMAGE_HIDDEN) {
                png(320, 320, Color(0x55, 0x3D, 0x67), Color(0xF6, 0x4C, 0x72))
            },
            SampleFile(AttachmentKind.FILE, FILE_TEXT) {
                "Liste du matériel\n- tente\n- réchaud\n- lampe frontale\n".toByteArray()
            },
            SampleFile(AttachmentKind.FILE, FILE_PDF, ::pdf),
            SampleFile(AttachmentKind.AUDIO, AUDIO_MEMO) { wav(seconds = 2) },
            SampleFile(AttachmentKind.IMAGE, PAGE_LEASE_1) { page(1, photo = true) },
            SampleFile(AttachmentKind.IMAGE, PAGE_LEASE_1_DONE) { page(1) },
            SampleFile(AttachmentKind.IMAGE, PAGE_LEASE_2) { page(2, photo = true) },
            SampleFile(AttachmentKind.IMAGE, PAGE_LEASE_2_DONE) { page(2) },
            SampleFile(AttachmentKind.FILE, TEXT_LEASE_1) {
                pageText(PAGE_LEASE_1_DONE, LEASE_TEXTS[0])
            },
            SampleFile(AttachmentKind.FILE, TEXT_LEASE_2) {
                pageText(PAGE_LEASE_2_DONE, LEASE_TEXTS[1])
            },
            SampleFile(AttachmentKind.FILE, PDF_INSURANCE) { documentPdf(INSURANCE_TEXTS) },
            SampleFile(AttachmentKind.FILE, TEXT_INSURANCE) {
                pdfImportText(INSURANCE_TEXTS, INSURANCE_TEXTS.size, NOW)
                    .file
                    .copy(source = PDF_INSURANCE)
                    .encode()
                    .toByteArray()
            },
            SampleFile(AttachmentKind.IMAGE, PAGE_INSURANCE) { page(3, photo = true) },
            SampleFile(AttachmentKind.IMAGE, PAGE_INSURANCE_DONE) { page(3) },
            SampleFile(AttachmentKind.IMAGE, PAGE_HEALTH) { page(4, photo = true) },
            SampleFile(AttachmentKind.IMAGE, PAGE_HEALTH_DONE) { page(4) },
        )

    /** The texts of the pages, as the index of the search holds them: file and pages. */
    private val pageTextIndex: List<Pair<String, List<String>>>
        get() =
            listOf(
                TEXT_LEASE_1 to listOf(LEASE_TEXTS[0]),
                TEXT_LEASE_2 to listOf(LEASE_TEXTS[1]),
                TEXT_INSURANCE to INSURANCE_TEXTS,
            )

    /** An image page of a document: a photo, the page made of it, and its text (if read). */
    internal fun imagePage(
        number: Int,
        photo: String,
        done: String,
        text: String? = null,
    ): NotePage =
        NotePage(
            id = "5a3b1e0000000000000000005a%06x".format(number),
            original = NoteFile(photo, "IMG_20261103_$number.jpg", "image/jpeg"),
            processed = done,
            settings =
                PageSettings(
                    autoColorMode = PageColorMode.COLOR,
                    sourceWidth = PAGE_WIDTH,
                    sourceHeight = PAGE_HEIGHT,
                ),
            text = text?.let { PageTextRef(it, done) },
        )

    /** The identity of the note number [number] of the set (1 is the first of [notes]). */
    fun noteId(number: Int): String = "5a3b1e00000000000000000000%06x".format(number)

    private fun labelId(number: Int): String = "5a3b1e0000000000000000001b%06x".format(number)

    private const val MEETING_LINK = "https://example.org/budget"
    private const val MEETING_BODY =
        "Ordre du jour\n" +
            "Budget du trimestre à valider avant vendredi.\n" +
            "Voir le tableau : $MEETING_LINK\n" +
            "Commande : ./gradlew :desktop:run\n" +
            "Ancien point reporté"

    /** Where [part] is in this text. */
    private fun String.span(part: String): NoteSpan {
        val start = indexOf(part)
        check(start >= 0)
        return NoteSpan(start, start + part.length)
    }

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    /** The notes of the set with their identities, dates counted back from [now]. */
    fun notes(now: Long = NOW): List<Pair<String, Note>> {
        val notes =
            listOf(
                Note(
                    title = "Réunion d'équipe",
                    body = MEETING_BODY,
                    spans =
                        listOf(
                            MEETING_BODY.span("Ordre du jour").copy(bold = true),
                            MEETING_BODY.span("Budget").copy(italic = true),
                            MEETING_BODY.span(MEETING_LINK)
                                .copy(link = true, linkData = MEETING_LINK),
                            MEETING_BODY.span("./gradlew :desktop:run").copy(monospace = true),
                            MEETING_BODY.span("Ancien point reporté").copy(strikethrough = true),
                        ),
                    pinned = true,
                    color = NoteColor.STORM.light,
                    labels = listOf(LABEL_WORK),
                    timestamp = now - 3 * DAY,
                    modifiedTimestamp = now - 2 * HOUR,
                ),
                Note(
                    type = NoteType.LIST,
                    title = "Courses de la semaine",
                    items =
                        listOf(
                            NoteItem("Fruits et légumes"),
                            // In progress: a subtask (its task shown in progress), a task
                            NoteItem(
                                "Pommes",
                                isChild = true,
                                startedTimestamp = now - 20 * MINUTE,
                            ),
                            NoteItem(
                                "Carottes",
                                checked = true,
                                isChild = true,
                                checkedTimestamp = now - HOUR,
                            ),
                            NoteItem("Poireaux", isChild = true),
                            NoteItem("Pain complet", startedTimestamp = now - DAY),
                            NoteItem("Lait d'avoine", checked = true, checkedTimestamp = now - DAY),
                            NoteItem("Café en grains"),
                            NoteItem("Épicerie", collapsed = true),
                            NoteItem("Riz", isChild = true),
                            NoteItem("Lentilles", isChild = true),
                        ),
                    pinned = true,
                    color = NoteColor.MINT.light,
                    labels = listOf(LABEL_SHOPPING),
                    timestamp = now - 2 * DAY,
                    modifiedTimestamp = now - HOUR,
                ),
                Note(
                    title = "Week-end à la mer",
                    body = "Train de 8 h 12, retour dimanche soir.\nPenser aux jumelles.",
                    images =
                        listOf(
                            NoteFile(IMAGE_BEACH, "plage.png", "image/png"),
                            NoteFile(IMAGE_MAP, "carte.png", "image/png"),
                            NoteFile(IMAGE_PHOTO, "IMG_2041.jpg", "image/jpeg"),
                        ),
                    labels = listOf(LABEL_TRAVEL),
                    color = NoteColor.SAND.light,
                    timestamp = now - 6 * DAY,
                    modifiedTimestamp = now - 5 * DAY,
                ),
                Note(
                    title = "Bivouac : matériel",
                    body = "La liste complète est dans le fichier joint.",
                    files =
                        listOf(
                            NoteFile(FILE_TEXT, "materiel.txt", "text/plain"),
                            NoteFile(FILE_PDF, "reservation.pdf", "application/pdf"),
                        ),
                    labels = listOf(LABEL_TRAVEL, LABEL_HOME),
                    timestamp = now - 8 * DAY,
                    modifiedTimestamp = now - 8 * DAY,
                ),
                Note(
                    title = "Mémo vocal",
                    body = "Idée de mélodie enregistrée dans le train.",
                    audios =
                        listOf(NoteAudio(AUDIO_MEMO, duration = 2_000, timestamp = now - 4 * DAY)),
                    labels = listOf(LABEL_IDEAS),
                    color = NoteColor.DUSK.light,
                    timestamp = now - 4 * DAY,
                    modifiedTimestamp = now - 4 * DAY,
                ),
                Note(
                    title = "Rendez-vous dentiste",
                    body = "Cabinet du centre, 2e étage.",
                    reminders =
                        listOf(
                            NoteReminder(id = 0, dateTime = now + 2 * DAY),
                            NoteReminder(
                                id = 1,
                                dateTime = now + 30 * DAY,
                                repetition = NoteRepetition(6, RepetitionUnit.MONTHS),
                            ),
                        ),
                    color = NoteColor.CORAL.light,
                    timestamp = now - 10 * DAY,
                    modifiedTimestamp = now - 9 * DAY,
                ),
                Note(
                    body =
                        "Une note sans titre, sur une seule ligne un peu longue pour voir où elle est coupée dans la liste.",
                    timestamp = now - 30 * MINUTE,
                    modifiedTimestamp = now - 30 * MINUTE,
                ),
                Note(
                    title = "Lectures",
                    body =
                        (1..40).joinToString("\n") { line ->
                            "$line. Un paragraphe de la longue note, pour faire défiler l'éditeur et la carte."
                        },
                    labels = listOf(LABEL_IDEAS),
                    viewMode = NoteViewMode.READ_ONLY,
                    timestamp = now - 20 * DAY,
                    modifiedTimestamp = now - 12 * DAY,
                ),
                Note(
                    type = NoteType.LIST,
                    title = "Travaux du jardin",
                    items =
                        listOf(
                            NoteItem(
                                "Tailler la haie",
                                checked = true,
                                checkedTimestamp = now - 3 * DAY,
                            ),
                            NoteItem(
                                "Semer les fèves",
                                checked = true,
                                checkedTimestamp = now - 2 * DAY,
                            ),
                            NoteItem("Rentrer les pots avant le gel"),
                        ),
                    labels = listOf(LABEL_HOME),
                    color = NoteColor.SAGE.light,
                    timestamp = now - 7 * DAY,
                    modifiedTimestamp = now - 2 * DAY,
                ),
                Note(
                    title = "日本語 · العربية · Ελληνικά 🎉",
                    body = "Des écritures variées : 東京, مرحبا, Καλημέρα, et des émojis 🌊🏔️👩‍💻.",
                    color = NoteColor.FLOWER.light,
                    timestamp = now - 15 * DAY,
                    modifiedTimestamp = now - 15 * DAY,
                ),
                Note(
                    title = "Couleur personnalisée",
                    body = "Une couleur qui n'est pas dans la palette.",
                    color = "#8FD3F4",
                    timestamp = now - 16 * DAY,
                    modifiedTimestamp = now - 16 * DAY,
                ),
                Note(
                    type = NoteType.LIST,
                    title = "Liste vide",
                    timestamp = now - 17 * DAY,
                    modifiedTimestamp = now - 17 * DAY,
                ),
                Note(
                    folder = NoteFolder.ARCHIVED,
                    title = "Déclaration d'impôts 2025",
                    body = "Envoyée le 12 mai, accusé de réception rangé.",
                    labels = listOf(LABEL_HOME),
                    timestamp = now - 180 * DAY,
                    modifiedTimestamp = now - 170 * DAY,
                ),
                Note(
                    folder = NoteFolder.ARCHIVED,
                    type = NoteType.LIST,
                    title = "Valise d'été",
                    items =
                        listOf(
                            NoteItem("Maillot", checked = true, checkedTimestamp = now - 90 * DAY),
                            NoteItem(
                                "Crème solaire",
                                checked = true,
                                checkedTimestamp = now - 90 * DAY,
                            ),
                        ),
                    labels = listOf(LABEL_TRAVEL),
                    color = NoteColor.ORANGE.light,
                    timestamp = now - 100 * DAY,
                    modifiedTimestamp = now - 90 * DAY,
                ),
                Note(
                    folder = NoteFolder.DELETED,
                    title = "Brouillon à jeter",
                    body = "Plus besoin de cette note.",
                    timestamp = now - 5 * DAY,
                    modifiedTimestamp = now - DAY,
                ),
                Note(
                    folder = NoteFolder.DELETED,
                    type = NoteType.LIST,
                    title = "Ancienne liste",
                    items =
                        listOf(
                            NoteItem("Terminé", checked = true, checkedTimestamp = now - 40 * DAY)
                        ),
                    timestamp = now - 60 * DAY,
                    modifiedTimestamp = now - 3 * DAY,
                ),
                Note(
                    hidden = true,
                    title = "Codes de la maison",
                    body = "Portail : 4521\nAlarme : 9034 (inventés pour les essais)",
                    images = listOf(NoteFile(IMAGE_HIDDEN, "plan.png", "image/png")),
                    labels = listOf(LABEL_HOME),
                    timestamp = now - 50 * DAY,
                    modifiedTimestamp = now - 45 * DAY,
                ),
                Note(
                    hidden = true,
                    type = NoteType.LIST,
                    title = "Idées de cadeaux",
                    items =
                        listOf(
                            NoteItem("Livre de recettes"),
                            NoteItem(
                                "Place de concert",
                                checked = true,
                                checkedTimestamp = now - DAY,
                            ),
                        ),
                    pinned = true,
                    color = NoteColor.BLOSSOM.light,
                    timestamp = now - 12 * DAY,
                    modifiedTimestamp = now - DAY,
                ),
                Note(
                    hidden = true,
                    folder = NoteFolder.ARCHIVED,
                    title = "Journal de mai",
                    body = "Une note masquée et archivée.",
                    timestamp = now - 190 * DAY,
                    modifiedTimestamp = now - 185 * DAY,
                ),
                Note(
                    hidden = true,
                    folder = NoteFolder.DELETED,
                    title = "Ancien mot de passe",
                    body = "Une note masquée dans la corbeille.",
                    timestamp = now - 70 * DAY,
                    modifiedTimestamp = now - 2 * DAY,
                ),
                // The documents (sous-étape 17 of archive/document-scanning): two pages scanned by
                // the phone, their text read; an imported PDF with a page scanned after it; a
                // hidden document
                Note(
                    type = NoteType.DOCUMENT,
                    title = "Bail de l'appartement",
                    pages =
                        listOf(
                            imagePage(1, PAGE_LEASE_1, PAGE_LEASE_1_DONE, TEXT_LEASE_1),
                            imagePage(2, PAGE_LEASE_2, PAGE_LEASE_2_DONE, TEXT_LEASE_2),
                        ),
                    timestamp = now - 19 * DAY,
                    modifiedTimestamp = now - 3 * HOUR,
                ),
                Note(
                    type = NoteType.DOCUMENT,
                    title = "Contrat d'assurance",
                    body = "Reçu par courrier le 2 novembre.",
                    pages =
                        listOf(
                            NotePage(
                                id = "5a3b1e0000000000000000005b000001",
                                kind = NotePageKind.PDF,
                                original =
                                    NoteFile(
                                        PDF_INSURANCE,
                                        "contrat-assurance.pdf",
                                        "application/pdf",
                                    ),
                                pageCount = INSURANCE_TEXTS.size,
                                text = PageTextRef(TEXT_INSURANCE, PDF_INSURANCE, partial = true),
                            ),
                            imagePage(3, PAGE_INSURANCE, PAGE_INSURANCE_DONE),
                        ),
                    timestamp = now - 8 * DAY,
                    modifiedTimestamp = now - 8 * DAY,
                ),
                Note(
                    type = NoteType.DOCUMENT,
                    hidden = true,
                    title = "Carnet de santé de Moka",
                    body = "Vaccin fait le 12 mars, rappel dans un an.",
                    pages = listOf(imagePage(4, PAGE_HEALTH, PAGE_HEALTH_DONE)),
                    timestamp = now - 30 * DAY,
                    modifiedTimestamp = now - 30 * DAY,
                ),
            )
        return notes.mapIndexed { index, note -> noteId(index + 1) to note }
    }

    /** The identity of a note of the set that was deleted for good (it left a trace). */
    val deletedNoteId: String = noteId(0xDE1)

    /**
     * Writes the set in [storage]: labels, files, notes, and one note deleted for good. Blocks.
     * What is already there is kept; a note or a label of the set that exists is written over.
     *
     * @return how many notes were written
     */
    fun fill(storage: NotesStorage, now: Long = NOW): Int {
        for (file in files) {
            storage.attachments.add(file.kind, file.name, ByteArrayInputStream(file.content()))
        }
        val notes = notes(now)
        storage.database.writeBlocking {
            labels.forEachIndexed { index, value -> addLabel(value, labelId(index + 1)) }
            reorderLabels(labels)
            for ((id, note) in notes) putNote(id, note)
            for ((name, texts) in pageTextIndex) putPageTexts(name, texts)
            putNote(deletedNoteId, Note(title = "Supprimée définitivement"))
            deleteNote(deletedNoteId)
        }
        return notes.size
    }

    // --- Made-up files: always the same bytes ---

    private fun png(width: Int, height: Int, from: Color, to: Color) =
        image(width, height, from, to, "png")

    /** A gradient with a few shapes: enough to tell the images apart in a list. */
    private fun image(width: Int, height: Int, from: Color, to: Color, format: String): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING,
            RenderingHints.VALUE_ANTIALIAS_ON,
        )
        graphics.paint = java.awt.GradientPaint(0f, 0f, from, width.toFloat(), height.toFloat(), to)
        graphics.fillRect(0, 0, width, height)
        graphics.color = Color(255, 255, 255, SHAPE_ALPHA)
        graphics.fillOval(width / 8, height / 6, width / 3, width / 3)
        graphics.color = Color(0, 0, 0, SHAPE_ALPHA)
        graphics.fillRect(width / 2, height / 2, width / 3, height / 4)
        graphics.dispose()
        val out = ByteArrayOutputStream()
        check(ImageIO.write(image, format, out)) { "No image writer for $format" }
        return out.toByteArray()
    }

    private const val SHAPE_ALPHA = 90

    /** A recording: a 440 Hz tone, mono, 16 bits, 8 kHz. Never the microphone. */
    private fun wav(seconds: Int): ByteArray {
        val samples = seconds * WAV_RATE
        val data = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until samples) {
            val value = sin(2 * PI * WAV_TONE_HZ * index / WAV_RATE) * WAV_AMPLITUDE
            data.putShort(value.toInt().toShort())
        }
        val header = ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(WAV_HEADER_BYTES - 8 + samples * 2)
        header.put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(WAV_FORMAT_BYTES)
        header.putShort(1).putShort(1).putInt(WAV_RATE).putInt(WAV_RATE * 2)
        header.putShort(2).putShort(WAV_BITS)
        header.put("data".toByteArray()).putInt(samples * 2)
        return header.array() + data.array()
    }

    private const val WAV_RATE = 8_000
    private const val WAV_TONE_HZ = 440.0
    private const val WAV_AMPLITUDE = 12_000
    private const val WAV_HEADER_BYTES = 44
    private const val WAV_FORMAT_BYTES = 16
    private const val WAV_BITS: Short = 16

    private const val PAGE_WIDTH = 620
    private const val PAGE_HEIGHT = 877

    /**
     * A page of a document (made up): a white sheet with a title and lines of grey "text", a little
     * different for each [number]; as a [photo], the sheet on a dark table.
     */
    private fun page(number: Int, photo: Boolean = false): ByteArray {
        val image = BufferedImage(PAGE_WIDTH, PAGE_HEIGHT, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = if (photo) Color(0x3A, 0x33, 0x2E) else Color.WHITE
        graphics.fillRect(0, 0, PAGE_WIDTH, PAGE_HEIGHT)
        val margin = if (photo) PAGE_WIDTH / 12 else 0
        graphics.color = Color(0xFA, 0xF8, 0xF2)
        graphics.fillRect(margin, margin, PAGE_WIDTH - 2 * margin, PAGE_HEIGHT - 2 * margin)
        val left = margin + PAGE_WIDTH / 10
        val right = PAGE_WIDTH - margin - PAGE_WIDTH / 10
        graphics.color = Color(0x2B, 0x2D, 0x42)
        graphics.fillRect(left, margin + 70, (right - left) * 2 / 3, 22)
        graphics.color = Color(0x9A, 0x9C, 0xA6)
        var y = margin + 130
        var line = 0
        while (y < PAGE_HEIGHT - margin - 60) {
            val width = (right - left) * (70 + (line * 7 + number * 13) % 30) / 100
            graphics.fillRect(left, y, width, 9)
            y += if ((line + number) % 6 == 5) 40 else 22
            line++
        }
        graphics.dispose()
        val out = ByteArrayOutputStream()
        check(ImageIO.write(image, "jpg", out))
        return out.toByteArray()
    }

    /** The file of the text read from the page [source] (made up, without the places of words). */
    private fun pageText(source: String, text: String): ByteArray =
        PageTextFile(
                source = source,
                engine = "tesseract",
                languages = "fra",
                timestamp = NOW,
                pages = listOf(PageTextContent(text = text, origin = PageTextOrigin.OCR)),
            )
            .encode()
            .toByteArray()

    /**
     * A PDF of A4 pages with a line of text on each ([texts]; an empty text: a page without text,
     * as a page scanned elsewhere, a grey block in its place).
     */
    private fun documentPdf(texts: List<String>): ByteArray {
        val objects = ArrayList<String>()
        objects += "<< /Type /Catalog /Pages 2 0 R >>"
        val kids = texts.indices.joinToString(" ") { "${3 + it * 2} 0 R" }
        objects += "<< /Type /Pages /Kids [$kids] /Count ${texts.size} >>"
        val font = 3 + texts.size * 2
        texts.forEachIndexed { index, text ->
            val content =
                if (text.isEmpty()) "0.6 g 72 600 450 120 re f\n"
                else
                    "0.17 0.18 0.26 rg 72 760 300 16 re f\n0 g BT /F1 14 Tf 72 720 Td ($text) Tj ET\n" +
                        "0.6 g 72 680 420 8 re f 72 660 380 8 re f 72 640 400 8 re f\n"
            objects +=
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents ${4 + index * 2} 0 R " +
                    "/Resources << /Font << /F1 $font 0 R >> >> >>"
            objects += "<< /Length ${content.length} >>\nstream\n${content}endstream"
        }
        objects += "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = ArrayList<Int>()
        objects.forEachIndexed { index, body ->
            offsets.add(out.length)
            out.append("${index + 1} 0 obj\n$body\nendobj\n")
        }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (offset in offsets) out.append("%010d 00000 n \n".format(offset))
        out.append(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n"
        )
        return out.toString().toByteArray(Charsets.US_ASCII)
    }

    /** A one-page PDF with one line of text. */
    private fun pdf(): ByteArray {
        val text = "BT /F1 18 Tf 24 72 Td (Reservation de test) Tj ET\n"
        val objects =
            listOf(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 144] /Contents 4 0 R " +
                    "/Resources << /Font << /F1 5 0 R >> >> >>",
                "<< /Length ${text.length} >>\nstream\n${text}endstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = ArrayList<Int>()
        objects.forEachIndexed { index, body ->
            offsets.add(out.length)
            out.append("${index + 1} 0 obj\n$body\nendobj\n")
        }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (offset in offsets) out.append("%010d 00000 n \n".format(offset))
        out.append(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n"
        )
        return out.toString().toByteArray(Charsets.US_ASCII)
    }
}
