package com.filmenglish.player

import com.filmenglish.player.MainActivity.Cue
import org.junit.Assert.*
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class ContextTest {
    private fun at(s: String, k: Int) = ContextGloss.resolve(s, k, true)

    @Test
    fun screenshot() {
        val x = ContextGloss.resolve("Just like that?", 1, true, paired = "Bu kadar mı?")
        assertEquals("gibi, bu şekilde", x.word?.meaning)
        assertEquals("Edat", x.word?.type)
        assertEquals("Öylece mi? / Bu kadar mı?", x.phrase?.meaning)
        assertTrue("şaşkın" in x.explanation)
    }

    @Test
    fun everyToken() {
        for (k in 0..2) assertEquals(
            StudyTools.Phrase(0, 2, "Öylece mi? / Bu kadar mı?"),
            at("JUST\nLIKE THAT?", k).phrase,
        )
    }

    @Test
    fun differentMeanings() {
        for ((s, i) in
            listOf(
                "I like that." to 1,
                "I just like that song." to 2,
                "Do you like this?" to 2,
                "I really liked it." to 2,
                "She likes him." to 1,
            )) {
            assertEquals(s, "sevmek, beğenmek", at(s, i).word?.meaning)
            assertNull(s, at(s, i).phrase)
        }
    }

    @Test
    fun verbAndComparisonInOneLine() {
        assertEquals("Fiil", at("I like people like you.", 1).word?.type)
        assertEquals("Edat", at("I like people like you.", 3).word?.type)
    }

    @Test
    fun differentClauses() {
        val s = "I like you. Just like that?"
        assertEquals("Fiil", at(s, 1).word?.type)
        assertEquals(3, at(s, 4).phrase?.first)
        assertNull(at("Just! Like cats?", 1).phrase)
    }

    @Test
    fun instruction() {
        assertEquals("böyle", at("Do it like this.", 2).phrase?.meaning)
        assertEquals("öylece, bir anda", at("He did it just like that.", 4).phrase?.meaning)
    }

    @Test
    fun compare() {
        assertTrue(at("He looks like you.", 2).phrase!!.meaning.contains("benzemek"))
        assertEquals("gibi", at("Run like the wind!", 1).word?.meaning)
        assertEquals("tıpkı … gibi", at("Just like me.", 1).phrase?.meaning)
    }

    @Test
    fun request() {
        for ((s, i) in
            listOf(
                "I would like some tea." to 2,
                "I’d like to go." to 1,
                "Would you like coffee?" to 2,
            )) {
            assertTrue(at(s, i).word!!.meaning.contains("istemek"))
            assertEquals("kibarca istemek", at(s, i).phrase?.meaning)
        }
    }

    @Test
    fun desire() {
        assertEquals("canı … istemek", at("I feel like sleeping.", 2).phrase?.meaning)
        assertTrue(at("I feel like a stranger.", 2).phrase!!.meaning.contains("hissetmek"))
        assertTrue(at("I feel like I'm lost.", 2).phrase!!.meaning.contains("hissetmek"))
    }

    @Test
    fun question() {
        assertEquals("nasıl bir şey?", at("What’s it like?", 2).phrase?.meaning)
        assertEquals("nasıl bir şey?", at("What is it like?", 3).phrase?.meaning)
    }

    @Test
    fun bank() {
        assertEquals("kıyı", at("Beside the river bank.", 3).word?.meaning)
        assertEquals("banka", at("The bank approved the loan.", 1).word?.meaning)
        assertNull(at("The bank.", 1).word)
    }

    @Test
    fun nearby() {
        val c =
            listOf(
                Cue(0, 800, "I need money."),
                Cue(900, 1510, "The bank?"),
                Cue(9000, 10200, "The river."),
            )
        val n = ContextGloss.neighbours(c, c[1])
        assertEquals(listOf("I need money."), n)
        val guess = ContextGloss.resolve("The bank?", 1, true, n).word!!
        assertEquals("banka", guess.meaning)
        assertTrue(guess.nearby)
        assertNull(ContextGloss.resolve("The bank?", 1, true, listOf("River", "Cash")).word)
        assertEquals("kıyı", ContextGloss.resolve("River bank", 1, true, n).word?.meaning)
    }

    @Test
    fun paired() {
        val r = ContextGloss.resolve("The bank.", 1, true, paired = "Bankaya gidiyoruz.").word!!
        assertTrue(r.nearby)
        assertEquals("banka", r.meaning)
    }

    @Test
    fun reverse() {
        assertEquals("by the way", ContextGloss.resolve("Bu arada", 1, false).phrase?.meaning)
        assertNull(ContextGloss.resolve("Just like that?", 1, false).word)
    }

    @Test
    fun preservesOldPatterns() {
        assertEquals("vazgeçmek", at("He gave up.", 1).phrase?.meaning)
        assertEquals("hemen şimdi", at("Right now", 0).phrase?.meaning)
    }

    @Test
    fun unknown() {
        assertNull(at("Amazing.", 0).word)
        assertNull(at("?", 0).phrase)
    }
}
