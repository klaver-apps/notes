package com.klaver.notes.shared.merge

/**
 * The most comparisons of two lines made to find which lines of a part were rewritten: a part with
 * more lines than that is merged without looking for them (the merge is still right, less fine).
 */
private const val MAX_LINE_COMPARISONS = 20_000L

/** What [mergeText] does of a part that both versions changed, each in its own way. */
internal enum class OnConflict {
    /** Both versions of the lines are kept, those of the first version above the others. */
    KEEP_BOTH,
    /** The lines of the first version are kept; the caller keeps the second version elsewhere. */
    TAKE_FIRST,
}

/**
 * [length] characters of a version, from [source], are the characters of the result from [target].
 */
internal class TextRun(val source: Int, val target: Int, val length: Int)

/**
 * @property text the merged text
 * @property conflicts how many parts were changed by both versions, each in its own way
 * @property fromBase where the characters of the base that are still there are in [text]
 * @property fromFirst where the characters of the first version that were kept are in [text]
 * @property fromSecond same for the second version
 */
internal class TextMerge(
    val text: String,
    val conflicts: Int,
    val fromBase: List<TextRun>,
    val fromFirst: List<TextRun>,
    val fromSecond: List<TextRun>,
)

/**
 * Merges two versions of a text that both come from [base] (three-way merge): what one version
 * changed and the other left is taken from the one that changed it, so nothing typed in either is
 * lost. The texts are compared line by line, then word by word in the lines that changed: two
 * changes in one line are both kept when they don't touch the same words. When they do, see
 * [onConflict].
 *
 * A change that both versions made alike is one change: lines or words that both added are there
 * once, and a version that already holds the changes of the other one (the result of an earlier
 * merge, merged again against an older base) is the result.
 *
 * Without [base] (`null`), what the two versions have in common is taken as the base: the result
 * has the lines of both.
 *
 * The result is the same for (first, second) and (second, first) except for the place of the lines
 * of a conflict: the caller chooses which version is the first.
 */
internal fun mergeText(
    base: String?,
    first: String,
    second: String,
    onConflict: OnConflict,
): TextMerge {
    if (first == second && (base == null || base == first)) {
        val whole = listOf(TextRun(0, 0, first.length))
        return TextMerge(first, 0, if (base == null) emptyList() else whole, whole, whole)
    }
    // Each text ends with a line break that is not its own: every line then has one, and lines
    // can be put one after another whatever the versions they come from
    val a = Lines(first)
    val b = Lines(second)
    val o =
        if (base != null) {
            Lines(base)
        } else {
            val common = diff(a.lines, b.lines)
            Lines(a.lines.filterIndexed { index, _ -> common[index] >= 0 })
        }
    val ids = HashMap<String, Int>()
    fun intern(lines: Lines) = IntArray(lines.count) { ids.getOrPut(lines.lines[it]) { ids.size } }
    val chunks = diff3(intern(o), intern(a), intern(b))

    val merger = TextMerger(mapBase = base != null)
    fun part(oFrom: Int, oTo: Int, aFrom: Int, aTo: Int, bFrom: Int, bTo: Int) {
        val oStart = o.offsets[oFrom]
        val aStart = a.offsets[aFrom]
        val bStart = b.offsets[bFrom]
        val oText = o.text.substring(oStart, o.offsets[oTo])
        val aText = a.text.substring(aStart, a.offsets[aTo])
        val bText = b.text.substring(bStart, b.offsets[bTo])
        when {
            aText == oText -> merger.appendChanged(bText, bStart, oText, oStart, aStart, false)
            bText == oText -> merger.appendChanged(aText, aStart, oText, oStart, bStart, true)
            aText == bText -> merger.appendChanged(aText, aStart, oText, oStart, -1, true, bStart)
            else ->
                merger.appendBothChanged(oText, aText, bText, oStart, aStart, bStart, onConflict)
        }
    }
    /** The lines of a part that changed, in the three versions: the half-open ranges of each. */
    fun resolve(
        oStart: Int,
        oEnd: Int,
        aStart: Int,
        aEnd: Int,
        bStart: Int,
        bEnd: Int,
        split: Boolean,
    ) {
        val oLines = o.lines.subList(oStart, oEnd)
        val aLines = a.lines.subList(aStart, aEnd)
        val bLines = b.lines.subList(bStart, bEnd)
        if (aLines == oLines || bLines == oLines || aLines == bLines) {
            part(oStart, oEnd, aStart, aEnd, bStart, bEnd)
            return
        }
        val comparisons = oLines.size.toLong() * (aLines.size + bLines.size)
        if (split && comparisons in 1..MAX_LINE_COMPARISONS) {
            // A line rewritten is still the line it was: where both versions have, in the same
            // order, lines of the base as they were or rewritten, the part is cut there, and
            // each of those lines is merged word by word on its own
            // (a line that both versions have alike is that line, not another one rewritten)
            var unique = oLines.size
            val added = HashMap<String, Int>()
            fun ids(lines: List<String>, others: List<String>) =
                IntArray(lines.size) { index ->
                    val line = lines[index]
                    val same = oLines.indexOf(line)
                    when {
                        same >= 0 -> same
                        line in others -> added.getOrPut(line) { unique++ }
                        else ->
                            oLines.indexOfFirst { similar(it, line) }.takeIf { it >= 0 } ?: unique++
                    }
                }
            val parts =
                diff3(
                    IntArray(oLines.size) { oLines.indexOf(oLines[it]) },
                    ids(aLines, bLines),
                    ids(bLines, aLines),
                )
            if (parts.any { it.stable }) {
                for (sub in parts) {
                    if (sub.stable) {
                        for (line in 0 until sub.baseEnd - sub.baseStart) {
                            val oLine = oStart + sub.baseStart + line
                            val aLine = aStart + sub.firstStart + line
                            val bLine = bStart + sub.secondStart + line
                            part(oLine, oLine + 1, aLine, aLine + 1, bLine, bLine + 1)
                        }
                    } else {
                        resolve(
                            oStart + sub.baseStart,
                            oStart + sub.baseEnd,
                            aStart + sub.firstStart,
                            aStart + sub.firstEnd,
                            bStart + sub.secondStart,
                            bStart + sub.secondEnd,
                            false,
                        )
                    }
                }
                return
            }
        }
        // The lines that both versions have at the start and at the end of what they changed
        // are one change made by both, apart from what each one changed between them
        var aFrom = aStart
        var bFrom = bStart
        var aTo = aEnd
        var bTo = bEnd
        while (aFrom < aTo && bFrom < bTo && a.lines[aFrom] == b.lines[bFrom]) {
            aFrom++
            bFrom++
        }
        while (aTo > aFrom && bTo > bFrom && a.lines[aTo - 1] == b.lines[bTo - 1]) {
            aTo--
            bTo--
        }
        if (aFrom == aStart && aTo == aEnd) {
            part(oStart, oEnd, aStart, aEnd, bStart, bEnd)
            return
        }
        // Such a line is a line of the base that both rewrote alike if it is close to the line
        // of the base at that place, else a line that both added
        var oFrom = oStart
        var oTo = oEnd
        for (offset in 0 until aFrom - aStart) {
            val rewritten = oFrom < oTo && similar(o.lines[oFrom], a.lines[aStart + offset])
            val oNext = if (rewritten) oFrom + 1 else oFrom
            part(
                oFrom,
                oNext,
                aStart + offset,
                aStart + offset + 1,
                bStart + offset,
                bStart + offset + 1,
            )
            oFrom = oNext
        }
        val endOfBase = IntArray(aEnd - aTo)
        for (offset in endOfBase.indices) {
            val rewritten = oTo > oFrom && similar(o.lines[oTo - 1], a.lines[aEnd - 1 - offset])
            if (rewritten) oTo--
            endOfBase[offset] = if (rewritten) 1 else 0
        }
        part(oFrom, oTo, aFrom, aTo, bFrom, bTo)
        for (offset in endOfBase.indices.reversed()) {
            val oNext = oTo + endOfBase[offset]
            part(oTo, oNext, aEnd - 1 - offset, aEnd - offset, bEnd - 1 - offset, bEnd - offset)
            oTo = oNext
        }
    }
    for (chunk in chunks) {
        if (chunk.stable) {
            val aStart = a.offsets[chunk.firstStart]
            merger.append(
                a.text.substring(aStart, a.offsets[chunk.firstEnd]),
                o.offsets[chunk.baseStart],
                aStart,
                b.offsets[chunk.secondStart],
            )
        } else {
            resolve(
                chunk.baseStart,
                chunk.baseEnd,
                chunk.firstStart,
                chunk.firstEnd,
                chunk.secondStart,
                chunk.secondEnd,
                true,
            )
        }
    }
    val text = merger.text.toString().removeSuffix("\n")
    return TextMerge(
        text,
        merger.conflicts,
        merger.fromBase.clippedTo(text.length),
        merger.fromFirst.clippedTo(text.length),
        merger.fromSecond.clippedTo(text.length),
    )
}

/**
 * A text and its lines, each with its line break; the last one gets a line break it didn't have.
 */
private class Lines(val lines: List<String>) {
    constructor(text: String) : this(split(text))

    val count: Int
        get() = lines.size

    val text: String = lines.joinToString("")

    /** The offset of each line in [text], and the length of [text] at the end. */
    val offsets: IntArray =
        IntArray(lines.size + 1).also { offsets ->
            for (index in lines.indices) offsets[index + 1] = offsets[index] + lines[index].length
        }

    private companion object {
        fun split(text: String): List<String> {
            val lines = ArrayList<String>()
            var start = 0
            while (true) {
                val end = text.indexOf('\n', start)
                if (end < 0) break
                lines.add(text.substring(start, end + 1))
                start = end + 1
            }
            lines.add(text.substring(start) + "\n")
            return lines
        }
    }
}

private class TextMerger(val mapBase: Boolean) {
    val text = StringBuilder()
    var conflicts = 0
    val fromBase = ArrayList<TextRun>()
    val fromFirst = ArrayList<TextRun>()
    val fromSecond = ArrayList<TextRun>()

    private fun run(runs: MutableList<TextRun>, source: Int, target: Int, length: Int) {
        if (length > 0 && source >= 0) runs.add(TextRun(source, target, length))
    }

    /** A part that is the same in the three versions. */
    fun append(part: String, baseStart: Int, firstStart: Int, secondStart: Int) {
        if (mapBase) run(fromBase, baseStart, text.length, part.length)
        run(fromFirst, firstStart, text.length, part.length)
        run(fromSecond, secondStart, text.length, part.length)
        text.append(part)
    }

    /**
     * A part that one version changed to [part] and the other left as [basePart]: the words of
     * [basePart] still in [part] are those of the base and of the version that left them.
     *
     * @param fromFirstVersion whether [part] is of the first version
     * @param unchangedStart where [basePart] starts in the version that left it, -1 if both
     *   versions changed it to [part]
     * @param sameStart where [part] starts in the other version, when both changed it to [part]
     */
    fun appendChanged(
        part: String,
        partStart: Int,
        basePart: String,
        baseStart: Int,
        unchangedStart: Int,
        fromFirstVersion: Boolean,
        sameStart: Int = -1,
    ) {
        val target = text.length
        val changed = if (fromFirstVersion) fromFirst else fromSecond
        val unchanged = if (fromFirstVersion) fromSecond else fromFirst
        run(changed, partStart, target, part.length)
        run(unchanged, sameStart, target, part.length)
        if (basePart.isNotEmpty() && part.isNotEmpty()) {
            val baseTokens = Tokens(basePart)
            val tokens = Tokens(part, baseTokens.ids)
            val matches = diff(baseTokens.ids(), tokens.ids())
            baseTokens.forEachMatch(matches, tokens) { baseOffset, offset, length ->
                if (mapBase) run(fromBase, baseStart + baseOffset, target + offset, length)
                if (unchangedStart >= 0) {
                    run(unchanged, unchangedStart + baseOffset, target + offset, length)
                }
            }
        }
        text.append(part)
    }

    /**
     * The lines of two parts added at the same place: those of the first version in their order,
     * and, where they are among them, the lines of the second one. A line both have (in the same
     * order) is there once. An empty line is nobody's: never taken for a line of the other.
     */
    private fun appendUnion(
        firstPart: String,
        secondPart: String,
        firstStart: Int,
        secondStart: Int,
    ) {
        val aStarts = lineStarts(firstPart)
        val bStarts = lineStarts(secondPart)
        fun keys(part: String, starts: IntArray, side: Char) =
            List(starts.size - 1) { index ->
                part.substring(starts[index], starts[index + 1]).let {
                    if (it.isBlank()) "\u0000$side$index" else it
                }
            }
        val matches = diff(keys(firstPart, aStarts, 'a'), keys(secondPart, bStarts, 'b'))
        fun first(index: Int) {
            val length = aStarts[index + 1] - aStarts[index]
            run(fromFirst, firstStart + aStarts[index], text.length, length)
            text.appendRange(firstPart, aStarts[index], aStarts[index + 1])
        }
        fun second(index: Int) {
            val length = bStarts[index + 1] - bStarts[index]
            run(fromSecond, secondStart + bStarts[index], text.length, length)
            text.appendRange(secondPart, bStarts[index], bStarts[index + 1])
        }
        var next = 0
        for (index in matches.indices) {
            val match = matches[index]
            if (match < 0) {
                first(index)
                continue
            }
            while (next < match) second(next++)
            // The line of both: once
            val length = bStarts[match + 1] - bStarts[match]
            run(fromSecond, secondStart + bStarts[match], text.length, length)
            first(index)
            next = match + 1
        }
        while (next < bStarts.size - 1) second(next++)
    }

    /** A part that the two versions changed, each in its own way. */
    fun appendBothChanged(
        basePart: String,
        firstPart: String,
        secondPart: String,
        baseStart: Int,
        firstStart: Int,
        secondStart: Int,
        onConflict: OnConflict,
    ) {
        // Empty lines added by one version where the other one added lines, nothing rewritten: a
        // new line just started on one device. Its line break is not the one of the lines of
        // the other device: both are kept, the empty lines first (word by word, they were taken
        // for the same break, and what was typed next went to the end of the line of the other
        // device)
        if (
            basePart.isEmpty() &&
                onConflict == OnConflict.KEEP_BOTH &&
                firstPart.isBlank() != secondPart.isBlank()
        ) {
            fun first() {
                run(fromFirst, firstStart, text.length, firstPart.length)
                text.append(firstPart)
            }
            fun second() {
                run(fromSecond, secondStart, text.length, secondPart.length)
                text.append(secondPart)
            }
            if (firstPart.isBlank()) {
                first()
                second()
            } else {
                second()
                first()
            }
            return
        }
        val o = Tokens(basePart)
        val a = Tokens(firstPart, o.ids)
        val b = Tokens(secondPart, o.ids)
        val oIds = o.ids()
        val aIds = a.ids()
        val bIds = b.ids()
        // What the result takes of the words of each version, in order; null if both versions
        // changed the same words, each in its own way
        class Piece(val aFrom: Int, val aTo: Int, val bFrom: Int, val bTo: Int, val oFrom: Int)
        fun pieces(): List<Piece>? {
            val pieces = ArrayList<Piece>()
            for (chunk in diff3(oIds, aIds, bIds)) {
                val aFrom = chunk.firstStart
                val aTo = chunk.firstEnd
                val bFrom = chunk.secondStart
                val bTo = chunk.secondEnd
                val oFrom = chunk.baseStart
                val oTo = chunk.baseEnd
                fun first() = pieces.add(Piece(aFrom, aTo, -1, -1, -1))
                fun second() = pieces.add(Piece(-1, -1, bFrom, bTo, -1))
                when {
                    chunk.stable -> pieces.add(Piece(aFrom, aTo, bFrom, bTo, oFrom))
                    oIds.sameRange(oFrom, oTo, aIds, aFrom, aTo) -> second()
                    oIds.sameRange(oFrom, oTo, bIds, bFrom, bTo) -> first()
                    aIds.sameRange(aFrom, aTo, bIds, bFrom, bTo) ->
                        pieces.add(Piece(aFrom, aTo, bFrom, bTo, -1))
                    else -> {
                        // The words both versions put at the start and at the end are one
                        // change made by both; between them, one may have changed nothing
                        var start = 0
                        while (
                            aFrom + start < aTo &&
                                bFrom + start < bTo &&
                                aIds[aFrom + start] == bIds[bFrom + start]
                        ) {
                            start++
                        }
                        var end = 0
                        while (
                            aTo - end > aFrom + start &&
                                bTo - end > bFrom + start &&
                                aIds[aTo - end - 1] == bIds[bTo - end - 1]
                        ) {
                            end++
                        }
                        val firstKept = oIds.sameRange(oFrom, oTo, aIds, aFrom + start, aTo - end)
                        val secondKept = oIds.sameRange(oFrom, oTo, bIds, bFrom + start, bTo - end)
                        if (!firstKept && !secondKept) return null
                        pieces.add(Piece(aFrom, aFrom + start, bFrom, bFrom + start, -1))
                        if (firstKept) {
                            pieces.add(Piece(-1, -1, bFrom + start, bTo - end, -1))
                        } else {
                            pieces.add(Piece(aFrom + start, aTo - end, -1, -1, -1))
                        }
                        pieces.add(Piece(aTo - end, aTo, bTo - end, bTo, -1))
                    }
                }
            }
            return pieces
        }
        val pieces = pieces()
        val conflict = pieces == null
        if (conflict) {
            // A version that has all the lines of the other one has its changes already (it is
            // the result of an earlier merge of the two): it is the result
            if (firstPart.linesAllIn(secondPart)) {
                run(fromSecond, secondStart, text.length, secondPart.length)
                text.append(secondPart)
                return
            }
            if (secondPart.linesAllIn(firstPart)) {
                run(fromFirst, firstStart, text.length, firstPart.length)
                text.append(firstPart)
                return
            }
            // A version that only erased the lines doesn't hide what the other one wrote in them
            val erasedByFirst = firstPart.isBlank() && secondPart.isNotBlank()
            val erasedBySecond = secondPart.isBlank() && firstPart.isNotBlank()
            if (!erasedByFirst && !erasedBySecond) conflicts++
            // Lines that both versions added at the same place, none of them rewritten: the lines
            // they have in common are there once. Both versions can hold the same lines without
            // their base having them: a version that was merged with the other one on the other
            // device, then merged here against an older base (versions that cross on the channel,
            // sous-étape 28). Put one after the other, those lines were there twice. An empty
            // line added there by one version erases nothing: it is kept too (a new line just
            // started on one device, where the other one adds a line)
            if (basePart.isEmpty() && onConflict == OnConflict.KEEP_BOTH) {
                appendUnion(firstPart, secondPart, firstStart, secondStart)
                return
            }
            // The lines of both, whole: words of two versions of a sentence are not mixed
            if (!erasedByFirst) {
                run(fromFirst, firstStart, text.length, firstPart.length)
                text.append(firstPart)
            }
            if (erasedByFirst || (onConflict == OnConflict.KEEP_BOTH && !erasedBySecond)) {
                run(fromSecond, secondStart, text.length, secondPart.length)
                text.append(secondPart)
            }
            return
        }
        for (piece in pieces!!) {
            val target = text.length
            if (piece.aFrom >= 0) {
                val from = a.offset(piece.aFrom)
                val length = a.offset(piece.aTo) - from
                run(fromFirst, firstStart + from, target, length)
                if (piece.bFrom >= 0)
                    run(fromSecond, secondStart + b.offset(piece.bFrom), target, length)
                if (mapBase && piece.oFrom >= 0) {
                    run(fromBase, baseStart + o.offset(piece.oFrom), target, length)
                }
                text.appendRange(firstPart, from, from + length)
            } else {
                val from = b.offset(piece.bFrom)
                val length = b.offset(piece.bTo) - from
                run(fromSecond, secondStart + from, target, length)
                text.appendRange(secondPart, from, from + length)
            }
        }
    }
}

/** Where each line of [part] starts (every line ends with its line break), then its length. */
private fun lineStarts(part: String): IntArray {
    val starts = ArrayList<Int>()
    var start = 0
    while (start < part.length) {
        starts.add(start)
        val end = part.indexOf('\n', start)
        start = if (end < 0) part.length else end + 1
    }
    starts.add(part.length)
    return starts.toIntArray()
}

/**
 * The words of a text: letters and digits that follow each other are one word, any other character
 * is a word of its own (the two halves of a character outside the basic plane stay together).
 */
private class Tokens(val text: String, val ids: HashMap<String, Int> = HashMap()) {
    private val starts: IntArray

    init {
        val starts = ArrayList<Int>()
        var index = 0
        while (index < text.length) {
            starts.add(index)
            val char = text[index]
            index++
            if (char.isLetterOrDigit()) {
                while (index < text.length && text[index].isLetterOrDigit()) index++
            } else if (
                char.isHighSurrogate() && index < text.length && text[index].isLowSurrogate()
            ) {
                index++
            }
        }
        starts.add(text.length)
        this.starts = starts.toIntArray()
    }

    val count: Int
        get() = starts.size - 1

    /** Where the word [index] starts in [text], the length of [text] for [count]. */
    fun offset(index: Int) = starts[index]

    /** A number for each word, the same for the same word in the texts that share [ids]. */
    fun ids(): IntArray =
        IntArray(count) { ids.getOrPut(text.substring(starts[it], starts[it + 1])) { ids.size } }

    /**
     * Calls [action] for each run of words matched with words of [other] ([matches], from [diff]):
     * where the run starts in this text, where in [other], and its length in characters.
     */
    fun forEachMatch(
        matches: IntArray,
        other: Tokens,
        action: (offset: Int, otherOffset: Int, length: Int) -> Unit,
    ) {
        var index = 0
        while (index < count) {
            if (matches[index] < 0) {
                index++
                continue
            }
            val first = index
            while (index + 1 < count && matches[index + 1] == matches[index] + 1) index++
            index++
            action(starts[first], other.offset(matches[first]), starts[index] - starts[first])
        }
    }
}

/**
 * Whether [new] can be [old] rewritten: one starts or ends with the other, or half of their words
 * are the same.
 */
internal fun similar(old: String, new: String): Boolean {
    val before = old.trim()
    val after = new.trim()
    if (before.isEmpty() || after.isEmpty()) return false
    if (
        after.startsWith(before) ||
            before.startsWith(after) ||
            after.endsWith(before) ||
            before.endsWith(after)
    ) {
        return true
    }
    val oldWords = words(before)
    val newWords = words(after)
    if (oldWords.isEmpty() || newWords.isEmpty()) return false
    val common = diff(oldWords, newWords).count { it >= 0 }
    return 2 * common >= maxOf(oldWords.size, newWords.size)
}

private val notWord = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String): List<String> =
    text.split(notWord).filter { it.isNotEmpty() }.map { it.lowercase() }

/** Whether the lines of this text are all in [other], in the same order. */
private fun String.linesAllIn(other: String): Boolean {
    if (length > other.length) return false
    val lines = split('\n')
    val matches = diff(lines, other.split('\n'))
    return matches.all { it >= 0 }
}

private fun List<TextRun>.clippedTo(length: Int): List<TextRun> = mapNotNull { run ->
    when {
        run.target >= length -> null
        run.target + run.length > length -> TextRun(run.source, run.target, length - run.target)
        else -> run
    }
}
