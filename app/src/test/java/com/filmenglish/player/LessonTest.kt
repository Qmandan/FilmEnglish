package com.filmenglish.player

import org.junit.Assert.*
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class LessonTest {
    @Test
    fun progressive() {
        val phrase = "I really want to learn English."
        val prompts = (0..3).map { PracticeTools.prompt(phrase, it) }
        assertEquals(phrase, prompts[0])
        assertEquals(listOf(0, 2, 4), prompts.take(3).map { Regex("____").findAll(it).count() })
        assertFalse(prompts[3].contains("English"))
    }

    @Test
    fun thresholds() {
        assertFalse(PracticeTools.eligible(MainActivity.Cue(10, 10, "No")))
        assertFalse(PracticeTools.eligible(MainActivity.Cue(0, 24000, "No")))
        assertTrue(PracticeTools.eligible(MainActivity.Cue(0, 2000, "Yes.")))
    }

    @Test
    fun rhythmIgnoresLeadingAndTrailingSilence() {
        val r = Rhythm()
        r.add(32000, false)
        r.add(16000, true)
        r.add(8000, false)
        r.add(8000, true)
        r.add(32000, false)
        assertEquals(2000, r.ms)
        assertEquals(1, r.pauses)
        assertEquals(8000, r.pauseSamples)
        assertEquals(120, r.rate(4))
        assertEquals(100, r.similarity(2000))
        assertEquals(50, r.similarity(4000))
        assertEquals(50, r.similarity(1000))
    }

    @Test
    fun briefGap() {
        val r = Rhythm()
        r.add(1600, true)
        r.add(4000, false)
        r.add(1600, true)
        assertEquals(0, r.pauses)
    }

    @Test
    fun progression() {
        for (m in listOf(Lesson.ROLE, Lesson.FLOW)) {
            for (ok in listOf(true, false)) {
                assertEquals("next", PracticeTools.nextAction(m, ok, 0, 0, false, true, true))
                assertEquals("end", PracticeTools.nextAction(m, ok, 0, 0, true, true, false))
            }
        }
    }

    @Test
    fun fadingStopsAtFour() {
        for (i in 0..2) assertEquals(
            "fade",
            PracticeTools.nextAction(Lesson.FADE, true, i, 0, false, false, false),
        )
        assertEquals("stop", PracticeTools.nextAction(Lesson.FADE, true, 3, 0, false, false, false))
    }

    @Test
    fun boundedRetries() {
        assertEquals("retry", PracticeTools.nextAction(Lesson.HARD, false, 0, 2, true, true, true))
        assertEquals("stop", PracticeTools.nextAction(Lesson.HARD, false, 0, 3, true, true, true))
    }
}
