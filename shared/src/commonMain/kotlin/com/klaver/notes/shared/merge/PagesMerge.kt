package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef

/**
 * Merges the pages of two versions of a document that both come from [base] (`null`: no known base,
 * the result has the pages of both). [first] is the version changed last: it decides where nothing
 * else does, on both devices alike; [firstIsLater]: it was changed strictly after [second] (not at
 * the same moment).
 *
 * The entries are named by their identity ([NotePage.id]):
 * - an entry **added** by a version is added, at the place it has in that version;
 * - an entry **removed** by a version is removed, unless the other version worked its image again
 *   since the base (another processed file, other settings): it stays then, as an item of a list
 *   that one device removed and the other one rewrote. A text read meanwhile (the OCR of the phone,
 *   in the background) doesn't keep a page the user removed;
 * - the **order** is merged by [mergeOrder]: what neither version moved stays in its order, an
 *   entry a version moved or added follows the entry it follows in that version;
 * - an entry **both versions hold** is merged part by part ([mergePage]): what it is made from, its
 *   image, its text.
 *
 * Nothing is lost but the older of two images of a page worked again on both sides (see
 * [mergePage]): an original is never dropped while its entry stays.
 */
internal fun mergePages(
    base: List<NotePage>?,
    first: List<NotePage>,
    second: List<NotePage>,
    firstIsLater: Boolean = false,
): List<NotePage> {
    val o = base.orEmpty().distinctBy { it.id }
    val a = first.distinctBy { it.id }
    val b = second.distinctBy { it.id }
    val inBase = o.associateBy { it.id }
    val inFirst = a.associateBy { it.id }
    val inSecond = b.associateBy { it.id }
    // A number for each entry: the order is merged on numbers
    val numbers = LinkedHashMap<String, Int>()
    for (page in o + a + b) if (page.id !in numbers) numbers[page.id] = numbers.size

    val merged = HashMap<String, NotePage>()
    val variants = HashMap<String, NotePage>()
    for (id in numbers.keys) {
        val before = inBase[id]
        val x = inFirst[id]
        val y = inSecond[id]
        when {
            x != null && y != null -> {
                val page = mergePage(before, x, y, firstIsLater)
                merged[id] = page.page
                page.variant?.let { variants[id] = it }
            }
            // Added by this version, or removed by the other one while this one worked it again
            x != null -> if (before == null || x.image() != before.image()) merged[id] = x
            y != null -> if (before == null || y.image() != before.image()) merged[id] = y
        }
    }

    val kept = merged.keys.mapTo(HashSet()) { numbers.getValue(it) }
    val order =
        mergeOrder(
            base?.let { o.map { numbers.getValue(it.id) } },
            a.map { numbers.getValue(it.id) },
            b.map { numbers.getValue(it.id) },
            kept,
        )
    val ids = numbers.keys.toList()
    val result = ArrayList<NotePage>(order.size + variants.size)
    for (number in order) {
        val id = ids[number]
        result += merged.getValue(id)
        // The other image of a page worked again on both sides, right after it. One that is known
        // already is an entry like the others: kept above, or removed since by a version
        variants[id]?.let { if (it.id !in numbers) result += it }
    }
    return result
}

/** @property variant another entry to keep after [page]: the image [page] could not keep */
private class PageMerge(val page: NotePage, val variant: NotePage? = null)

/** What an entry is made from: never changed once the entry is made. */
private data class PageSource(val kind: NotePageKind, val original: NoteFile?, val pageCount: Int)

/** The image shown of an entry and what made it: they go together. */
private data class PageImage(val processed: String?, val settings: PageSettings?)

private fun NotePage.source() = PageSource(kind, original, pageCount)

private fun NotePage.image() = PageImage(processed, settings)

/**
 * Merges two versions of one entry, [first] the one of the version of the document changed last.
 * - **What it is made from** (kind, original, number of pages) never changes; the first version
 *   decides if it ever differs.
 * - **Its image** ([NotePage.processed] and the [NotePage.settings] that made it, as one thing: the
 *   file is the image of these settings) is the one of the version that worked the page again since
 *   the base. When **both** did, each in its own way, the most recent one is kept (C1 of 21e of
 *   `archive/document-scanning`, the choice of the user): the image of the version changed last
 *   ([firstIsLater]; working a page again dates the document on both apps), or, changed at the same
 *   moment, the one chosen from the two files only (the names of their files). The other image is
 *   dropped, its files deleted as those of any image replaced. Merged again with either version
 *   (versions that cross on the channel), the same image stays: the result is dated as the version
 *   it took its image from, or chosen by the same names.
 * - **Without a base** (devices paired again, an old copy of a database), nothing tells which image
 *   is the more recent nor whether both were worked again: neither is dropped, the entry keeps one
 *   image and the other one becomes an entry of its own right after it ([PageMerge.variant]), with
 *   the same original; the user removes the one too many. Which one stays in place depends on the
 *   two images only, not on which version is the first: whatever versions are merged, in whatever
 *   order, the same two entries come out, once each (the identity of the second one is derived from
 *   the entry and from its file). Two files made from the same settings are the same image: one is
 *   kept, no second entry.
 * - **Its text** ([NotePage.text]) is the one of the version that changed it since the base. When
 *   both did, the text read from the image the entry now shows is kept (the one that is not to read
 *   again), a whole text rather than a partial one, else the one of the first version.
 *
 * "OCR to do again" is not merged: it is computed from the result ([NotePage.needsText]). An image
 * from one version and a text read from the image of before by the other one give a page to read
 * again, whose text is still searched.
 */
private fun mergePage(
    base: NotePage?,
    first: NotePage,
    second: NotePage,
    firstIsLater: Boolean,
): PageMerge {
    if (first == second) return PageMerge(first)
    val hasBase = base != null
    if (hasBase && first == base) return PageMerge(second)
    if (hasBase && second == base) return PageMerge(first)

    val source = threeWay(base?.source(), first.source(), second.source(), hasBase)
    val firstImage = first.image()
    val secondImage = second.image()
    var loser: NotePage? = null
    val image =
        when {
            firstImage == secondImage -> firstImage
            hasBase && firstImage == base!!.image() -> secondImage
            hasBase && secondImage == base!!.image() -> firstImage
            // The same file with other settings: the settings of the version changed last
            firstImage.processed == secondImage.processed -> firstImage
            // Worked again on both sides: the most recent image
            hasBase && firstIsLater -> firstImage
            else -> {
                // The file that stays is chosen from the two files only
                val firstStays =
                    compareValues(firstImage.processed, secondImage.processed) >= 0 // null is least
                val stays = if (firstStays) firstImage else secondImage
                val other = if (firstStays) second else first
                // Without a base, both are kept. Made from the same settings, or not made yet:
                // nothing of its own to keep
                if (
                    !hasBase &&
                        other.processed != null &&
                        firstImage.settings != secondImage.settings
                ) {
                    loser = other
                }
                stays
            }
        }
    val page =
        NotePage(
            id = first.id,
            kind = source.kind,
            original = source.original,
            processed = image.processed,
            settings = image.settings,
            pageCount = source.pageCount,
        )
    val merged = page.copy(text = mergePageText(base, first, second, page.fingerprint))
    val variant = loser?.let {
        it.copy(
            id = variantId(first.id, checkNotNull(it.processed)),
            kind = source.kind,
            original = source.original,
            pageCount = source.pageCount,
        )
    }
    return PageMerge(merged, variant)
}

/** The text of an entry whose image has the fingerprint [fingerprint] after the merge. */
private fun mergePageText(
    base: NotePage?,
    first: NotePage,
    second: NotePage,
    fingerprint: String,
): PageTextRef? {
    val x = first.text
    val y = second.text
    if (x == y) return x
    if (base != null && x == base.text) return y
    if (base != null && y == base.text) return x
    if (x == null) return y
    if (y == null) return x
    // 2: the text of the image shown; 1: of that image, pages still missing; 0: to read again
    fun PageTextRef.rank() = if (source != fingerprint) 0 else if (partial) 1 else 2
    return if (y.rank() > x.rank()) y else x
}

/**
 * The identity of the entry that keeps the image [processed] of the entry [id], the same on every
 * device and in every merge: the same image is never kept twice.
 */
internal fun variantId(id: String, processed: String): String = hash128("page\n$id\n$processed")
