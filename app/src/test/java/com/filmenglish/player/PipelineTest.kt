package com.filmenglish.player

import android.net.Uri
import com.filmenglish.player.MainActivity.Cue
import java.io.File
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Exercise the real stream, worker, persistence and resume paths without installing ML Kit models.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.media3.common.util.UnstableApi
class PipelineTest {
    private val ctx
        get() = RuntimeEnvironment.getApplication()

    private val lines =
        listOf(Cue(100, 700, "Please"), Cue(800, 2000, "wait."), Cue(3000, 3500, "Yes."))

    @Test
    fun identityIncludesModelAndAudioChannel() {
        assertTrue(FullSubtitle.canResume("small", "small", 2, 2))
        assertFalse(FullSubtitle.canResume("small", "base", 2, 2))
        assertFalse(FullSubtitle.canResume("small", "small", 2, 3))
        assertFalse(FullSubtitle.canResume("small", "small", null, 3))
    }

    @Test
    fun searchIncludesAllOverlappingTranslations() {
        val pairs =
            StudyTools.pairCues(
                lines,
                listOf(Cue(50, 400, "A"), Cue(400, 850, "B"), Cue(2000, 3000, "C")),
            )
        assertEquals("A B", pairs[lines[0]])
        assertEquals("B", pairs[lines[1]])
        assertFalse(pairs.containsKey(lines[2]))
    }

    @Test
    fun previewAndFinishAfterARevisedBoundary() {
        val uri = Uri.parse("content://local/incremental")
        val target = TurkishSubtitle.file(ctx, uri)
        val sizes = mutableListOf<Int>()
        TurkishSubtitle.Stream(ctx, uri, { false }, { it.uppercase(java.util.Locale.ROOT) }) {
                rows,
                _ ->
                sizes.add(rows.size)
            }
            .use { stream ->
                stream.schedule(listOf(lines.first().copy(text = "Before.")))
                val final = stream.finish(lines)
                assertEquals(listOf("PLEASE", "WAIT.", "YES."), final.map { it.text })
                assertEquals(final, AiSrt.read(target))
                assertEquals(listOf(100L, 800L, 3000L), final.map { it.start })
                assertEquals(1, sizes.first())
                assertEquals(3, sizes.last())
                assertFalse(File(target.path + ".checkpoint").exists())
            }
    }

    @Test
    fun badGroupTranslationFallsBackToIndividualCuesAndCaches() {
        val uri = Uri.parse("content://local/group")
        val values = mutableListOf<String>()
        TurkishSubtitle.Stream(
                ctx,
                uri,
                { false },
                {
                    values.add(it)
                    if ("|||" in it) "birleşik" else it
                },
            ) { _, _ ->
            }
            .use { stream ->
                val four = lines + lines.last().copy(start = 5000L, end = 6000L)
                assertEquals(four, stream.finish(four))
                assertEquals(1, values.count { it == "Yes." })
                assertTrue(values.first().contains("|||"))
            }
    }

    @Test
    fun stopAndResumeNeverCommitAPartialTranslation() {
        val uri = Uri.parse("content://local/paused")
        val target = TurkishSubtitle.file(ctx, uri)
        val checkpoint = File(target.path + ".checkpoint")
        var stop = false
        TurkishSubtitle.Stream(ctx, uri, { stop }, { it }) { rows, _ ->
                if (rows.size == 2) stop = true
            }
            .use { stream ->
                try {
                    stream.finish(lines)
                    fail("expected cancellation")
                } catch (_: CancellationException) {}
            }
        assertFalse(target.exists())
        assertTrue(checkpoint.isFile)
        val calls = mutableListOf<String>()
        TurkishSubtitle.Stream(
                ctx,
                uri,
                { false },
                {
                    calls.add(it)
                    it
                },
            ) { _, _ ->
            }
            .use { stream -> assertEquals(lines, stream.finish(lines)) }
        assertEquals(listOf("Yes."), calls)
        assertFalse(checkpoint.exists())
    }

    @Test
    fun offlineFallbackAndCachedModelSelection() {
        val settings = ctx.getSharedPreferences("settings", 0)
        settings.edit().remove("asrModel").commit()
        val small = ModelDownloader.selected(ctx)
        assertEquals("ggml-small.en-q5_1.bin", small.name)
        val f = small.file(ctx)
        f.parentFile!!.mkdirs()
        java.io.RandomAccessFile(f, "rw").use { it.setLength(190098681L) }
        try {
            settings.edit().putString("asrModel", "auto").commit()
            assertEquals(small, ModelDownloader.selected(ctx))
        } finally {
            f.delete()
            settings.edit().remove("asrModel").commit()
        }
    }

    @Test
    fun corruptModelIsRejectedBeforeNativeCode() {
        val f = ModelDownloader.modelFile(ctx)
        f.parentFile!!.mkdirs()
        f.writeText("corrupt")
        try {
            ModelDownloader.verify(ctx, f) { false }
            fail("expected invalid model")
        } catch (_: IllegalStateException) {}
        assertFalse(f.exists())
    }
}
