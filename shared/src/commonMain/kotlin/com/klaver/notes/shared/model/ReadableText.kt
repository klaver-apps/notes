package com.klaver.notes.shared.model

/*
 * The lines of the text read by the OCR of the phone (Tesseract) that a person can read. Tesseract
 * writes a line for anything that looks like ink: a photo, handwriting, a drawing, the keys of a
 * calculator give lines such as "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa". The cards and the panels of the
 * recognized text show the readable lines only (the whole text a click away); the search, its
 * index, the exports and the PDF keep the whole text.
 *
 * A line is readable when most of its tokens are words Tesseract was confident of (the `words` of
 * the page, those above a confidence of 50, which already uses the dictionaries of the languages)
 * and look like words. Calibrated on what Tesseract really read on the Pixel 7 test phone
 * (handwritten notes, photos of objects, a calculator, magazine pages, a printed course, invoices;
 * 2026-12-11): there, the confidence alone keeps runs of "|" and "+", and the shape alone keeps
 * words of handwriting Tesseract was unsure of.
 */

/** The lines of the text read from a page: all of them, and those a person can read. */
class ReadableLines(
    /** The whole text, as it was read. */
    val all: String,
    /**
     * The readable lines alone, in their order; a blank line where the text had one between them
     * (its paragraphs).
     */
    val readable: String,
    /** How many lines with something on them are left out of [readable]. */
    val hidden: Int,
) {
    /** The text shown: the readable lines, or every line when [showAll]. */
    fun shown(showAll: Boolean): String = if (showAll) all else readable
}

/**
 * The lines of this text, readable or not. The text of a PDF (taken out of the PDF itself) is real
 * text: always readable. A text read without its words (none stored) is judged on the shape of its
 * lines alone.
 */
fun PageTextContent.readableLines(): ReadableLines = Readability.of(this)

/**
 * The lines of the text read from each of these pages, page after page as [textsByPage] (the n-th
 * is the page n + 1, a PDF gives one a page): no line for a page whose text is not here. [read]
 * gives the file of the text of a name (`null`: not here).
 */
fun List<NotePage>.linesByPage(read: (String) -> PageTextFile?): List<ReadableLines> =
    flatMap { page ->
        val count = page.pageCount.coerceAtLeast(1)
        val file = page.text?.file?.takeIf { it.isNotEmpty() }?.let(read)
        List(count) { index ->
            file?.pages?.getOrNull(index)?.readableLines() ?: ReadableLines("", "", 0)
        }
    }

/**
 * The start of the readable lines of the text read from these pages, page after page (the pages of
 * a PDF each), at most [length] characters: what the card of a document shows. [read] gives the
 * file of the text of a name (`null`: not here); the files are read in the order of the pages until
 * the start is long enough.
 */
fun List<NotePage>.readableStart(read: (String) -> PageTextFile?, length: Int = 400): String {
    val start = StringBuilder()
    for (page in this) {
        val name = page.text?.file?.takeIf { it.isNotEmpty() } ?: continue
        val file = read(name) ?: continue
        for (content in file.pages.take(page.pageCount.coerceAtLeast(1))) {
            val readable = content.readableLines().readable
            if (readable.isBlank()) continue
            if (start.isNotEmpty()) start.append('\n')
            start.append(readable)
            if (start.length >= length) return start.substring(0, length)
        }
    }
    return start.toString()
}

/**
 * What the card of a document without title shows when its pages have no readable line (or no text
 * at all), in the dimmed style of the recognized text ([documentCardFallback]).
 */
sealed interface DocumentCardFallback {
    /** The name of the PDF imported first, as it was imported ("contrat.pdf"). */
    data class FileName(val name: String) : DocumentCardFallback

    /** "Scanned on Dec 3": a document of image pages, created at [timestamp]. */
    data class Scanned(val timestamp: Long) : DocumentCardFallback

    /** "Imported on Nov 28": the first page is an imported PDF without a name. */
    data class Imported(val timestamp: Long) : DocumentCardFallback
}

/**
 * What the card of a document titled [title], of [pages], created at [created], shows when none of
 * its pages has a readable line: nothing with a title (the title, the page and the number of pages
 * say enough); without one, the original name of the first imported PDF, else the date the document
 * was scanned or imported. `null` too for a document without pages (an empty note).
 */
fun documentCardFallback(
    title: String,
    pages: List<NotePage>,
    created: Long,
): DocumentCardFallback? {
    if (title.isNotBlank() || pages.isEmpty()) return null
    val name =
        pages.firstOrNull { it.kind == NotePageKind.PDF }?.original?.originalName?.trim().orEmpty()
    return when {
        name.isNotEmpty() -> DocumentCardFallback.FileName(name)
        pages.first().kind == NotePageKind.PDF -> DocumentCardFallback.Imported(created)
        else -> DocumentCardFallback.Scanned(created)
    }
}

/** The rules of [readableLines]. */
internal object Readability {

    /** Of the tokens that count, the share that must be good words. */
    private const val MIN_GOOD_SHARE = 0.6

    /** A stray symbol ("|", "~", "=") counts as half a bad token. */
    private const val SYMBOL_WEIGHT = 0.5

    /** The share of letters and digits among the characters of a line, at least. */
    private const val MIN_LETTERS_AND_DIGITS = 0.6

    /** Short words alone ("Il y a un an") make a line from this many. */
    private const val MIN_SHORT_WORDS = 3

    /** A Latin word that can be a line alone ("TOTAL", "Coquelicot"); "Out" can't. */
    private const val STRONG_LETTERS = 4

    /** A Latin word of this many letters counts as a word, a shorter one as a short word. */
    private const val WORD_LETTERS = 3

    /** A number that says something alone ("640", "128,40"); "7" doesn't. */
    private const val STRONG_DIGITS = 3

    /** A word of capitals without vowel is an acronym up to this length ("SNCF", "TTC"). */
    private const val MAX_ACRONYM = 5

    /** The most consonants in a row in a Latin word ("angstrom" has 5, "ngstr"). */
    private const val MAX_CONSONANTS = 6

    fun of(content: PageTextContent): ReadableLines {
        val text = content.text.trim()
        if (content.origin == PageTextOrigin.PDF || text.isEmpty()) {
            return ReadableLines(text, text, 0)
        }
        val lines = text.lines()
        val tokens = lines.map { tokens(it) }
        val confident = if (content.words.isEmpty()) null else confidence(tokens, content.words)
        val readable = StringBuilder()
        var hidden = 0
        var paragraph = false
        for ((index, line) in lines.withIndex()) {
            val lineTokens = tokens[index]
            when {
                lineTokens.isEmpty() -> paragraph = true
                isReadable(lineTokens, confident?.get(index)) -> {
                    if (readable.isNotEmpty()) readable.append(if (paragraph) "\n\n" else "\n")
                    readable.append(line.trim())
                    paragraph = false
                }
                else -> hidden++
            }
        }
        return ReadableLines(text, readable.toString(), hidden)
    }

    private fun tokens(line: String): List<String> {
        val tokens = ArrayList<String>()
        var start = -1
        for (index in line.indices) {
            if (line[index].isWhitespace()) {
                if (start >= 0) tokens += line.substring(start, index)
                start = -1
            } else if (start < 0) start = index
        }
        if (start >= 0) tokens += line.substring(start)
        return tokens
    }

    /**
     * Which tokens of each line are words Tesseract was confident of. Its text and its words come
     * from the same iterator, in the same order: the words are found in the text in their order; if
     * some are not (another engine), they are counted instead.
     */
    private fun confidence(tokens: List<List<String>>, words: List<PageWord>): List<BooleanArray> {
        val flat = tokens.flatten()
        val sure = BooleanArray(flat.size)
        var next = 0
        for ((index, token) in flat.withIndex()) {
            if (next < words.size && words[next].text == token) {
                sure[index] = true
                next++
            }
        }
        if (next < words.size) {
            val left = words.groupingBy { it.text }.eachCount().toMutableMap()
            for ((index, token) in flat.withIndex()) {
                val count = left[token] ?: 0
                sure[index] = count > 0
                if (count > 0) left[token] = count - 1
            }
        }
        var offset = 0
        return tokens.map { line ->
            sure.copyOfRange(offset, offset + line.size).also { offset += line.size }
        }
    }

    private fun isReadable(tokens: List<String>, confident: BooleanArray?): Boolean {
        var good = 0
        var bad = 0
        var symbols = 0
        var short = 0
        var substantial = false
        var strong = false
        for ((index, token) in tokens.withIndex()) {
            var kind = kind(token)
            if (kind.good && confident != null && !confident[index]) kind = Kind.BAD
            when (kind) {
                Kind.BAD -> bad++
                Kind.SYMBOL -> symbols++
                Kind.NEUTRAL -> Unit
                else -> {
                    good++
                    if (kind == Kind.SHORT) short++
                    if (kind == Kind.WORD || kind == Kind.STRONG) substantial = true
                    if (kind == Kind.STRONG) strong = true
                }
            }
        }
        if (good == 0 || good < MIN_GOOD_SHARE * (good + bad + SYMBOL_WEIGHT * symbols)) {
            return false
        }
        if (!substantial && short < MIN_SHORT_WORDS) return false
        if (good == 1 && !strong) return false
        var characters = 0
        var lettersAndDigits = 0
        for (token in tokens) {
            characters += token.length
            lettersAndDigits += token.count { it.isLetterOrDigit() }
        }
        return lettersAndDigits >= MIN_LETTERS_AND_DIGITS * characters
    }

    /** What a token is worth in a line. */
    private enum class Kind(val good: Boolean) {
        /** Can be a line alone: a long word, a number, a code, an address. */
        STRONG(true),
        /** A word of three letters. */
        WORD(true),
        /** A short word of the common ones ("de", "of", "à"). */
        SHORT(true),
        /** A small number ("3", "1er"). */
        NUMBER(true),
        /** Counts for nothing: a mark of punctuation, a capital alone ("A", "PC"). */
        NEUTRAL(false),
        /** A stray symbol ("|", "~", "="): half a bad token. */
        SYMBOL(false),
        BAD(false),
    }

    private fun kind(token: String): Kind {
        if (token.none { it.isLetterOrDigit() }) {
            return when {
                token.length == 1 -> if (token[0] in PROSE) Kind.NEUTRAL else Kind.SYMBOL
                token == "..." -> Kind.NEUTRAL
                token.length <= 2 && token.all { it in PROSE } -> Kind.NEUTRAL
                else -> Kind.BAD
            }
        }
        val core = core(token)
        val lower = core.lowercase()
        if (EMAIL.matches(core) || URL_STARTS.any { lower.startsWith(it) }) return Kind.STRONG
        val digits = core.count { it.isDigit() }
        val letters = core.count { it.isLetter() }
        if (letters == 0) {
            return when {
                !core.all { it.isDigit() || it in NUMBER_MARKS } || digits * 2 < core.length ->
                    Kind.BAD
                digits >= STRONG_DIGITS -> Kind.STRONG
                else -> Kind.NUMBER
            }
        }
        if (digits > 0) return code(core)
        if (!core.all { it.isLetter() || it in INNER_MARKS }) return Kind.BAD
        if (lower == "x") return Kind.NEUTRAL
        val script = script(core) ?: return Kind.BAD
        if (script != LATIN) {
            return if (script == CJK || letters >= 2) Kind.STRONG else Kind.SHORT
        }
        val upper = core.none { it.isLowerCase() }
        if (letters <= 2) {
            return when {
                lower in SHORT_WORDS && !(letters == 1 && upper) -> Kind.SHORT
                upper -> Kind.NEUTRAL
                // An elision whose apostrophe was read: "l'a", "d'y"
                letters == 2 && core.any { it in APOSTROPHES } -> Kind.SHORT
                else -> Kind.BAD
            }
        }
        if (!isLatinWord(core)) return Kind.BAD
        return if (letters >= STRONG_LETTERS) Kind.STRONG else Kind.WORD
    }

    /** A token of letters and digits: a code ("FR76", "N°84"), "1er", "10h30", "Hippocampe20". */
    private fun code(core: String): Kind {
        if (!core.all { it.isLetterOrDigit() || it in CODE_MARKS }) return Kind.BAD
        val letters = core.filter { it.isLetter() }
        // "2026年12月3日", "3-го": the rules of the Latin words don't apply
        val script = script(letters) ?: return Kind.BAD
        if (script != LATIN) return Kind.STRONG
        if (letters.none { it.isLowerCase() }) {
            return if (core.length >= STRONG_DIGITS) Kind.STRONG else Kind.NUMBER
        }
        if (NUMBERED.matches(core)) return Kind.STRONG
        if (ORDINAL.matches(core)) return Kind.NUMBER
        val word = WORD_NUMBER.matchEntire(core)?.groupValues?.get(1)
        return if (word != null && isLatinWord(word)) Kind.STRONG else Kind.BAD
    }

    /** The token without the marks around it: brackets, quotes, punctuation. */
    private fun core(token: String): String {
        var start = 0
        var end = token.length
        while (start < end && token[start] in OPENING) start++
        while (end > start && token[end - 1] in CLOSING) end--
        return token.substring(start, end)
    }

    /**
     * A word of Latin letters, maybe of parts ("peut-être", "l'état", "Vrai/faux", "U.S.A"): each
     * part with a case of a word ("maison", "MAISON", "Maison", "McDonald", "PDFs"), never three
     * times the same letter in a row (but "III"), and from three letters a vowel (but an acronym)
     * and not only vowels (but "eau", "oui"), and no more than [MAX_CONSONANTS] in a row.
     */
    private fun isLatinWord(word: String): Boolean {
        val parts = word.split(*INNER_MARKS.toCharArray()).filter { it.isNotEmpty() }
        return parts.isNotEmpty() &&
            parts.all { part ->
                val letters =
                    LIGATURES.entries.fold(part) { text, (ligature, plain) ->
                        text.replace(ligature, plain)
                    }
                isLatinPart(letters.filter { it.isLetter() })
            }
    }

    private fun isLatinPart(part: String): Boolean {
        if (part.isEmpty()) return true
        if (!hasCaseOfAWord(part)) return false
        val lower = part.lowercase()
        if (
            (2 until lower.length).any { lower[it] == lower[it - 1] && lower[it] == lower[it - 2] }
        ) {
            return part.all { it in ROMAN }
        }
        if (part.length < WORD_LETTERS) return true
        val vowels = lower.count { it in VOWELS }
        if (vowels == 0) return part.none { it.isLowerCase() } && part.length <= MAX_ACRONYM
        if (lower.all { it in VOWELS && it != 'y' } && lower !in VOWEL_WORDS) return false
        var run = 0
        for (letter in lower) {
            run = if (letter in VOWELS) 0 else run + 1
            if (run > MAX_CONSONANTS) return false
        }
        return true
    }

    /**
     * All small, all capitals, a capital first, or capitals each alone between small letters
     * ("iPhone", "McDonald"); capitals then small letters only for a plural ("PDFs").
     */
    private fun hasCaseOfAWord(part: String): Boolean {
        if (part.none { it.isUpperCase() } || part.none { it.isLowerCase() }) return true
        val capitals = part.indexOfFirst { !it.isUpperCase() }
        if (capitals >= 2) return part.substring(capitals) == "s"
        for (index in 1 until part.length) {
            if (!part[index].isUpperCase()) continue
            val before = part[index - 1]
            val after = part.getOrNull(index + 1)
            if (!before.isLowerCase() || after == null || !after.isLowerCase()) return false
        }
        return true
    }

    private const val LATIN = 0
    private const val GREEK = 1
    private const val CYRILLIC = 2
    private const val HEBREW = 3
    private const val ARABIC = 4
    private const val CJK = 5
    private const val OTHER = 6

    /**
     * The script of the letters of [word], `null` when it mixes two (Latin and Greek letters in a
     * word: garbage). The Chinese characters, the kana and the hangul are one script here (Japanese
     * mixes them).
     */
    private fun script(word: String): Int? {
        var found: Int? = null
        for (char in word) {
            if (!char.isLetter()) continue
            val script = scriptOf(char)
            if (found != null && found != script) return null
            found = script
        }
        return found
    }

    private fun scriptOf(char: Char): Int {
        val code = char.code
        return when {
            code < 0x0250 || code in 0x1E00..0x1EFF || code in 0xFB00..0xFB06 -> LATIN
            code in 0x0250..0x02AF -> LATIN
            code in 0x0370..0x03FF || code in 0x1F00..0x1FFF -> GREEK
            code in 0x0400..0x052F -> CYRILLIC
            code in 0x0590..0x05FF -> HEBREW
            code in 0x0600..0x06FF ||
                code in 0x0750..0x077F ||
                code in 0xFB50..0xFDFF ||
                code in 0xFE70..0xFEFF -> ARABIC
            code in 0x1100..0x11FF ||
                code in 0x3040..0x30FF ||
                code in 0x3130..0x318F ||
                code in 0x3400..0x4DBF ||
                code in 0x4E00..0x9FFF ||
                code in 0xAC00..0xD7AF ||
                code in 0xF900..0xFAFF -> CJK
            else -> OTHER
        }
    }

    /** Marks before a word, taken off: brackets, quotes, a dash, "#12", "№ 5". */
    private const val OPENING = "([{«\"“‘'¿¡„‹-–—「『（【〈《#№"

    /** Marks after a word, taken off. */
    private const val CLOSING = ")]}»\"”’',.;:!?…›-–—。、，！？：；」』）】〉》"

    /** Marks of prose, alone between words: they count for nothing. */
    private const val PROSE = "-–—•·:;!?€$£%&/«»\"'()….,*+№"

    /** Marks inside a word: "peut-être", "l'état", "Vrai/faux", "U.S.A", "n°". */
    private const val INNER_MARKS = "-–'’./°º"

    private const val APOSTROPHES = "'’"

    /** What a number holds besides its digits: "03/12/2026", "128,40", "1 200 €", "+33", "50%". */
    private const val NUMBER_MARKS = ".,:/'’-–+%€$£°"

    /** What a code holds besides its letters and digits: "COVID-19", "N°84", "A4/B2". */
    private const val CODE_MARKS = "°º-–./_"

    private const val VOWELS = "aeiouyàâäáãåæéèêëíìîïóòôöõøœúùûüýÿ"

    private const val ROMAN = "IVXLCDM"

    /** Words made of vowels only. */
    private val VOWEL_WORDS = setOf("eau", "oui", "aie", "aïe", "oie", "ouï", "ouïe", "eue", "eues")

    private val LIGATURES =
        mapOf(
            "ﬀ" to "ff",
            "ﬁ" to "fi",
            "ﬂ" to "fl",
            "ﬃ" to "ffi",
            "ﬄ" to "ffl",
            "ﬅ" to "st",
            "ﬆ" to "st",
        )

    /**
     * The common words of one or two letters (French, English, and a few of German, Spanish,
     * Italian, Portuguese, Dutch), and short abbreviations: a short token that is none of them is
     * taken for garbage ("ee", "ss", "j").
     */
    private val SHORT_WORDS =
        listOf(
                // French
                "a à y au ce ci de du en et il je la le lu ma me mi ne ni nu on or ou où sa se si " +
                    "ta te tu un va vu ça çà là eu",
                // English
                "am an as at be by do go he hi if in is it my no of oh ok so to up us we",
                // Other languages of Tesseract
                "ab da du er es im ja um wo zu al el ha lo su ya di do em na os ik op ze",
                // Abbreviations and units
                "mr dr st nr n° nº km kg cm mm ml mg cl dl pp vs cf ex",
            )
            .flatMap { it.split(' ') }
            .toSet()

    private val EMAIL = Regex("""[\w.+-]+@[\w-]+(\.[\w-]+)+""")

    private val URL_STARTS = listOf("http://", "https://", "www.")

    /** "n°12", "No.5", "nr.3": a number. */
    private val NUMBERED = Regex("""(?i)(n[°º]|no\.?|nr\.?)\d[\d./–-]*""")

    /** "1er", "2e", "10h30", "4x", "3ème". */
    private val ORDINAL = Regex("""\d+\p{Ll}{1,4}\d*""")

    /** "Hippocampe20": a word, then a number. */
    private val WORD_NUMBER = Regex("""(\p{L}{3,})\d{1,3}""")
}
