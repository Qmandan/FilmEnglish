package com.filmenglish.player

import com.filmenglish.player.MainActivity.Cue
import org.junit.Assert.*
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class StudyTest {
    @Test
    fun longestMatchingPhrase() {
        val p = StudyTools.phrase("I'll take care of it.", 2)!!
        assertEquals(1, p.first)
        assertEquals(3, p.last)
        assertTrue("bakım" in p.meaning)
    }

    @Test
    fun irregularVerb() {
        assertEquals("vazgeçmek", StudyTools.phrase("He gave up.", 1)?.meaning)
    }

    @Test
    fun punctuationStopsPhrase() {
        assertNull(StudyTools.phrase("Look! Up above.", 0))
    }

    @Test
    fun unrelatedWordIsNotAPhrase() {
        assertNull(StudyTools.phrase("They live in Izmir.", 2))
    }

    @Test
    fun contextUsesNearbyClues() {
        assertEquals("kıyı", StudyTools.sense("Walk to the river bank.", 4))
        assertEquals("banka", StudyTools.sense("The bank approved my loan.", 1))
        assertNull(StudyTools.sense("The bank.", 1))
    }

    @Test
    fun phraseInTurkish() {
        assertEquals("by the way", StudyTools.phrase("bu arada", 1)?.meaning)
    }

    @Test
    fun apostrophesAndCase() {
        assertEquals(100, StudyTools.score("Don't STOP!", "don’t stop.").percent)
    }

    @Test
    fun omittedWord() {
        assertEquals(listOf("very"), StudyTools.score("a very long road", "a long road").missing)
    }

    @Test
    fun insertedWord() {
        assertEquals(listOf("so"), StudyTools.score("very good", "so very good").extra)
    }

    @Test
    fun replacement() {
        assertEquals(50, StudyTools.score("the sea", "the sky").percent)
    }

    @Test
    fun smartPause() {
        assertFalse(StudyTools.showTranslation(2, false, 4000, true))
        assertTrue(StudyTools.showTranslation(2, true, 100, true))
        assertTrue(StudyTools.showTranslation(2, false, 0, false))
    }

    @Test
    fun smartDelay() {
        assertFalse(StudyTools.showTranslation(1, false, 1499, true))
        assertTrue(StudyTools.showTranslation(1, false, 1500, true))
        assertTrue(StudyTools.showTranslation(0, false, 0, true))
    }

    @Test
    fun workersBounded() {
        assertEquals(4, PipelineRules.workers(8, 0, false))
        assertEquals(3, PipelineRules.workers(8, 0, true))
        assertEquals(2, PipelineRules.workers(8, 2, true))
        assertEquals(1, PipelineRules.workers(1, 0, false))
    }

    @Test
    fun noInventedEta() {
        assertNull(PipelineRules.timing(2000, 0, 100))
        assertEquals(3000L, PipelineRules.timing(1000, 25, 100))
        assertEquals(0L, PipelineRules.timing(1000, 101, 100))
    }

    @Test
    fun onlyDigitalSilenceSkipped() {
        assertTrue(AiProtection.silent(shortArrayOf(0, -2, 2), 3))
        assertFalse(AiProtection.silent(shortArrayOf(0, -3, 2), 3))
        assertFalse(AiProtection.silent(shortArrayOf(Short.MIN_VALUE), 1))
    }

    private val en = listOf(Cue(0, 500, "I"), Cue(510, 850, "agree."), Cue(860, 1600, "Hello!"))
    private val tr = listOf(Cue(0, 500, "Ben"), Cue(510, 850, "katılıyorum."))

    @Test
    fun groupsRespectSentences() {
        assertEquals(2, PipelineRules.groupEnd(en, 0))
    }

    @Test
    fun groupsRespectGaps() {
        assertEquals(1, PipelineRules.groupEnd(listOf(en[0], Cue(1300, 1900, "agree.")), 0))
    }

    @Test
    fun exactSrtBytes() {
        assertEquals("1\n00:00:00,000 --> 00:00:00,500\nI\n\n", AiSrt.encode(en.take(1)))
    }

    @Test
    fun multilineAndLongTimestamp() {
        val input = listOf(Cue(360000111L, 360003412L, "İstanbul\nÇağrı"))
        assertEquals(input, AiSrt.parse(AiSrt.encode(input).replace("\n", "\r\n")))
    }

    @Test
    fun rejectBadDuration() {
        assertTrue(AiSrt.parse("00:00:05,000 --> 00:00:04,000\nhello").isEmpty())
    }

    @Test
    fun oldCheckpoint() {
        val raw = PipelineRules.digest(AiSrt.encode(en)) + "\n" + AiSrt.encode(tr)
        assertEquals(tr, PipelineRules.resumeTranslation(raw, en))
    }

    @Test
    fun growingCheckpoint() {
        val raw = "v5:" + PipelineRules.digest(AiSrt.encode(en.take(2))) + "\n" + AiSrt.encode(tr)
        assertEquals(tr, PipelineRules.resumeTranslation(raw, en))
        assertTrue(PipelineRules.resumeTranslation(raw, en.take(1)).isEmpty())
        val changed = listOf(en[0], en[1].copy(text = "disagree."), en[2])
        assertTrue(PipelineRules.resumeTranslation(raw, changed).isEmpty())
        assertEquals(1, PipelineRules.samePrefix(en, changed))
    }

    @Test
    fun changedAudioLanguage() {
        assertFalse(AudioExtractor.AudioTrack(1, "tur", "aac", 2).english)
        assertTrue(AudioExtractor.AudioTrack(0, "en-us", "aac", 2).english)
        assertTrue(AudioExtractor.AudioTrack(2, "und", "aac", 2).unknown)
    }

    @Test
    fun fullFilmSrtRoundTrip() {
        val long = List(2800) { i -> Cue(i * 2800L, i * 2800L + 1322, "Satır $i") }
        assertEquals(long, AiSrt.parse(AiSrt.encode(long)))
    }
}
