package com.klaver.notes.shared.sync.engine

/**
 * How far a synchronisation is, over everything the two devices exchange in both directions since
 * they were last up to date: the notes (and the notes deleted for good) and the files, counted one
 * by one in [done] and [total], and the bytes of these files. For the screens: "12 of 48 · 3.2 MB
 * of 40 MB" and a bar (C1 of 21f of `archive/document-scanning`).
 *
 * Both devices count the same things, each from its side ([SyncSession.amount]): what it sends,
 * what it receives, and what the other device told it is still to come
 * ([com.klaver.notes.shared.sync.SyncChanges.left],
 * [com.klaver.notes.shared.sync.SyncAttachmentRequest.more]). The totals grow while the session
 * learns what there is (the files of a note are known once the note is there); they are counted
 * again from zero once both devices are up to date.
 *
 * @property done the notes and the files exchanged
 * @property total the notes and the files to exchange, those exchanged included
 * @property bytesDone the bytes of files exchanged, those of a file on its way included
 * @property bytesTotal the bytes of the files to exchange, those exchanged included
 */
data class SyncAmount(
    val done: Int = 0,
    val total: Int = 0,
    val bytesDone: Long = 0,
    val bytesTotal: Long = 0,
) {
    /** Nothing to exchange is known: no progress to show. */
    val isEmpty: Boolean
        get() = total == 0 && bytesTotal == 0L

    /**
     * How far it is, from 0 to 1, for a bar: each note and each file counts as one, and each
     * [BYTES_PER_STEP] of a file as one more, so that a long file moves the bar as it comes.
     */
    val fraction: Float
        get() {
            val steps = total + bytesTotal.toDouble() / BYTES_PER_STEP
            if (steps <= 0.0) return 0f
            val reached = done + bytesDone.toDouble() / BYTES_PER_STEP
            return (reached / steps).toFloat().coerceIn(0f, 1f)
        }

    companion object {
        /** A piece of a file as it goes on the channel (`SyncLimits.fileChunkBytes`). */
        const val BYTES_PER_STEP = 256 * 1024
    }
}
