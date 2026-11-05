package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.Duration
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/**
 * Fuzzing of the deletion at the start of the app of the drafts of the plain text editor no editor
 * will read again (BUG-6-10, EditTextPlainActivity.deleteOrphanDrafts): random drafts and files of
 * a writing cut (".tmp"), used by an editor of the process or not, written before the device
 * started, since, a week ago or more, or in the future (a clock set back since). A draft is deleted
 * exactly when no editor uses it and it was written before the device started or more than
 * [EditTextPlainActivity.ORPHAN_DRAFT_AGE_MS] ago; nothing else in the cache is touched.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class DraftCleanupFuzzTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val drafts = File(context.cacheDir, "plain_text_drafts")

    @Suppress("UNCHECKED_CAST")
    private val draftsInUse: MutableSet<String> =
        EditTextPlainActivity::class
            .java
            .getDeclaredField("draftsInUse")
            .apply { isAccessible = true }
            .get(null) as MutableSet<String>

    @After
    fun tearDown() {
        draftsInUse.clear()
        drafts.deleteRecursively()
    }

    @Test
    fun `random drafts are deleted exactly when no editor can read them again`() {
        // The device started 10 days ago
        ShadowSystemClock.advanceBy(Duration.ofDays(10))
        val week = EditTextPlainActivity.ORPHAN_DRAFT_AGE_MS
        val other = File(context.cacheDir, "other.txt").apply { writeText("x") }
        val failures = mutableListOf<String>()
        for (seed in 0 until 300) {
            val random = Random(seed)
            drafts.deleteRecursively()
            drafts.mkdirs()
            draftsInUse.clear()
            val now = System.currentTimeMillis()
            val bootTime = now - SystemClock.elapsedRealtime()
            val expectedKept = mutableListOf<String>()
            val cases = mutableListOf<String>()
            repeat(random.nextInt(1, 8)) { index ->
                val base = "draft-$seed-$index"
                val name = if (random.nextInt(4) == 0) "$base.tmp" else base
                val inUse = random.nextInt(3) == 0
                if (inUse) draftsInUse += base
                val (kind, modified) =
                    when (random.nextInt(5)) {
                        0 -> "before start" to bootTime - random.nextLong(1_000, 30L * 86_400_000)
                        1 -> "recent" to now - random.nextLong(0, week - 60_000)
                        2 -> "a week ago" to now - week - random.nextLong(60_000, 2L * 86_400_000)
                        3 -> "future" to now + random.nextLong(60_000, 400L * 86_400_000)
                        else -> "just after start" to bootTime + random.nextLong(1_000, 60_000)
                    }
                File(drafts, name).apply {
                    writeText("texte $index")
                    setLastModified(modified)
                }
                val orphan = !inUse && (modified < bootTime || now - modified > week)
                if (!orphan) expectedKept += name
                cases += "$name ($kind${if (inUse) ", in use" else ""})"
            }
            runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }
            val kept = drafts.list()!!.sorted()
            if (kept != expectedKept.sorted()) {
                failures += "seed $seed $cases: kept $kept instead of ${expectedKept.sorted()}"
            }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertEquals(true, other.exists())
        other.delete()
    }

    /** No folder of drafts (never used, or the cache emptied by the system): nothing happens. */
    @Test
    fun `no folder of drafts is not an error`() {
        drafts.deleteRecursively()

        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }

        assertEquals(false, drafts.exists())
    }
}
