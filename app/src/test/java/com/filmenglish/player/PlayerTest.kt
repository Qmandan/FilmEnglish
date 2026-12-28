package com.filmenglish.player

import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.media3.common.util.UnstableApi
class PlayerTest {
    private fun withPlayer(block: (MainActivity) -> Unit) {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        try {
            a.uri = Uri.parse("content://local/movie")
            a.welcome.visibility = View.GONE
            a.showControls(true)
            shadowOf(Looper.getMainLooper()).idle()
            a.layoutVideo()
            shadowOf(Looper.getMainLooper()).idle()
            block(a)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun portraitKeepsTransportInPlace() {
        withPlayer { a ->
            assertTrue(a.portraitMode())
            assertTrue(a.view.height > 0)
            assertEquals(3, a.centerBar.childCount)
            assertEquals(a.view.bottom + a.dp(4), a.centerBar.top)
            val y = a.centerBar.top
            a.showControls(false)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(View.VISIBLE, a.centerBar.visibility)
            assertEquals(y, a.centerBar.top)
            assertEquals(View.GONE, a.overlay.visibility)
            assertEquals(View.GONE, a.topBar.visibility)
            a.root.performClick()
            assertEquals(View.VISIBLE, a.overlay.visibility)
            a.showControls(false)
            a.backButton.performClick()
            assertEquals(View.VISIBLE, a.overlay.visibility)
            a.showControls(false)
            a.forwardButton.performClick()
            assertEquals(View.VISIBLE, a.overlay.visibility)
        }
    }

    @Test
    fun lockAndUnlock() {
        withPlayer { a ->
            a.locked = true
            a.showControls(false)
            assertEquals(View.GONE, a.centerBar.visibility)
            a.root.performClick()
            assertEquals(View.GONE, a.overlay.visibility)
            a.onBackPressed()
            assertFalse(a.locked)
            assertEquals(View.VISIBLE, a.centerBar.visibility)
        }
    }

    @Test
    fun loopAndMarker() {
        withPlayer { a ->
            a.lastCue = MainActivity.Cue(1000, 1800, "Hello!")
            a.loopButton.performClick()
            assertTrue(a.loop)
            assertTrue(a.loopButton.text.contains("Açık"))
            a.showControls(false)
            assertEquals(View.VISIBLE, a.loopIndicator.visibility)
            a.loopButton.performClick()
            assertFalse(a.loop)
            assertEquals(View.GONE, a.loopIndicator.visibility)
            a.abStart = 100L
            a.abEnd = 500L
            a.showControls(false)
            assertTrue(a.loopIndicator.text.contains("A–B"))
            a.loopButton.performClick()
            assertNull(a.abEnd)
        }
    }

    @Test
    fun pauseRestoresMenu() {
        withPlayer { a ->
            a.player.play()
            a.showControls(false)
            a.play.performClick()
            assertFalse(a.player.playWhenReady)
            assertEquals(View.VISIBLE, a.overlay.visibility)
            assertFalse(a.canAutoHide())
        }
    }

    @Test
    fun learningAndMenuCanOpen() {
        withPlayer { a ->
            a.advancedMenu()
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
            ShadowAlertDialog.getLatestAlertDialog().dismiss()
            a.learningDialog()
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
            ShadowAlertDialog.getLatestAlertDialog().dismiss()
            a.aiManager()
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
            ShadowAlertDialog.getLatestAlertDialog().dismiss()
        }
    }

    @Test
    fun subtitlesAndTiming() {
        withPlayer { a ->
            val c = MainActivity.Cue(0L, 1000L, "Good morning.")
            a.tracks =
                listOf(
                    MainActivity.Track("İngilizce", listOf(c)),
                    MainActivity.Track("Türkçe", listOf(c.copy(text = "Günaydın."))),
                )
            a.selected = intArrayOf(0, 1)
            a.showControls(false)
            a.handler.removeCallbacks(a.tick)
            a.tick.run()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(View.VISIBLE, a.captions[0].visibility)
            assertEquals(View.VISIBLE, a.captions[1].visibility)
            assertEquals("Günaydın.", a.captions[1].text.toString())
            assertNull(a.cueAt(listOf(c), 1000))
            assertEquals(c, a.cueAt(listOf(c), 999))
            assertTrue((a.captions[0].parent as ViewGroup).indexOfChild(a.captions[0]) == 0)
        }
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-mdpi")
    fun landscapeHidesAll() {
        withPlayer { a ->
            assertFalse(a.portraitMode())
            a.showControls(false)
            assertEquals(View.GONE, a.centerBar.visibility)
            assertEquals(View.GONE, a.overlay.visibility)
            a.showControls(true)
            assertEquals(View.VISIBLE, a.centerBar.visibility)
        }
    }

    @Test
    fun voiceDialogRestoresPlayer() {
        withPlayer { a ->
            a.player.setPlaybackSpeed(.85f)
            var closes = 0
            val session =
                SpeechPractice(a, listOf(MainActivity.Cue(100, 500, "Hello")), 0) { closes++ }
            session.show()
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
            session.close()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, closes)
            assertEquals(.85f, a.player.playbackParameters.speed, .001f)
            assertFalse(a.player.playWhenReady)
        }
    }

    @Test
    fun difficultSentencesAreScopedAndRemoved() {
        withPlayer { a ->
            val one = PracticeTools.folder("movie1")
            val two = PracticeTools.folder("movie2")
            val c = MainActivity.Cue(100, 1000, "I like this.")
            repeat(2) { PracticeTools.mark(a.prefs, one, c, false) }
            assertEquals(setOf(PracticeTools.key(c)), a.prefs.getStringSet(one, emptySet()))
            assertTrue(a.prefs.getStringSet(two, emptySet()).orEmpty().isEmpty())
            PracticeTools.mark(a.prefs, one, c, true)
            assertTrue(a.prefs.getStringSet(one, emptySet()).orEmpty().isEmpty())
        }
    }

    @Test
    fun roleTurnsAndCleanup() {
        withPlayer { a ->
            val cues =
                listOf(MainActivity.Cue(100, 900, "Hello!"), MainActivity.Cue(1000, 1600, "Hi."))
            for (m in Lesson.values()) {
                a.player.volume = .65f
                a.player.setPlaybackSpeed(.85f)
                val practice = SpeechPractice(a, cues, 0, m, setOf(0)) {}
                practice.show()
                assertEquals(m != Lesson.ROLE, a.player.playWhenReady)
                a.player.volume = 0f
                practice.close()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(.65f, a.player.volume, .001f)
                assertEquals(.85f, a.player.playbackParameters.speed, .001f)
                assertFalse(a.player.playWhenReady)
            }
        }
    }

    @Test
    fun screenshotShowsLocalMeaningFirst() {
        withPlayer { a ->
            val c = MainActivity.Cue(0L, 5000L, "Just like that?")
            a.tracks =
                listOf(
                    MainActivity.Track("İngilizce", listOf(c)),
                    MainActivity.Track("Türkçe", listOf(c.copy(text = "Bu kadar mı?"))),
                )
            a.selected = intArrayOf(0, 1)
            a.player.play()
            a.showWordCard(c.text, 0, 1)
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertTrue(dialog.isShowing)
            assertFalse(a.player.playWhenReady)
            fun texts(v: View): List<android.widget.TextView> {
                if (v.visibility != View.VISIBLE) return emptyList()
                if (v is ViewGroup)
                    return (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
                return listOfNotNull(v as? android.widget.TextView)
            }
            fun visible() = texts(dialog.window!!.decorView)
            fun click(label: String) = visible().first { it.text.startsWith(label) }.performClick()
            fun has(label: String) = visible().any { label in it.text.toString() }
            assertTrue(has("gibi, bu şekilde"))
            assertTrue(has("Öylece mi? / Bu kadar mı?"))
            assertTrue(has("Edat"))
            assertFalse(has("sevmek"))
            click("Sözlük anlamları")
            assertTrue(has("sevmek"))
            click("Kalıp ·")
            assertTrue(has("Kalıbın anlamı"))
            click("Tek kelime")
            assertTrue(has("gibi, bu şekilde"))
            dialog.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(a.player.playWhenReady)
        }
    }
}
