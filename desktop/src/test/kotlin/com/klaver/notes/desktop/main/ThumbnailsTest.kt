package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.data.SampleData
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the caches of the images keep in memory ([Thumbnails]). */
class ThumbnailsTest {
    private val data = MainTestData()

    @After fun tearDown() = data.close()

    @Test
    fun anImageReadIsKeptAndForgottenWhenAsked() {
        val thumbnails = Thumbnails(data.storage.attachments)
        assertNull(thumbnails.peek(SampleData.IMAGE_BEACH))
        runBlocking {
            assertTrue(thumbnails.load(SampleData.IMAGE_BEACH) is Thumbnails.Result.Loaded)
            thumbnails.load(SampleData.IMAGE_MAP)
        }
        assertNotNull(thumbnails.peek(SampleData.IMAGE_BEACH))

        thumbnails.forget(listOf(SampleData.IMAGE_BEACH))
        assertNull(thumbnails.peek(SampleData.IMAGE_BEACH))
        assertNotNull(thumbnails.peek(SampleData.IMAGE_MAP))
    }

    /**
     * Sous-étape 23 (revue 22, remarque 9): the editor kept the images of a hidden note in its
     * caches. A cache that may not keep (the note of its editor is hidden) reads each time and
     * keeps nothing, and forgets what it kept as soon as the note is hidden.
     */
    @Test
    fun theImagesOfAHiddenNoteAreNeverKept() {
        var hidden = false
        val thumbnails = Thumbnails(data.storage.attachments, mayKeep = { !hidden })
        runBlocking { thumbnails.load(SampleData.IMAGE_BEACH) }
        assertNotNull(thumbnails.peek(SampleData.IMAGE_BEACH))

        // The note is hidden while its editor is open
        hidden = true
        assertNull(thumbnails.peek(SampleData.IMAGE_BEACH))
        runBlocking {
            assertTrue(thumbnails.load(SampleData.IMAGE_BEACH) is Thumbnails.Result.Loaded)
            assertTrue(thumbnails.load(SampleData.IMAGE_HIDDEN) is Thumbnails.Result.Loaded)
        }
        assertNull(thumbnails.peek(SampleData.IMAGE_BEACH))
        assertNull(thumbnails.peek(SampleData.IMAGE_HIDDEN))
        // Shown again: nothing of before was kept
        hidden = false
        assertNull(thumbnails.peek(SampleData.IMAGE_BEACH))
    }
}
