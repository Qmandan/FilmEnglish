package com.filmenglish.player
import org.junit.Assert.*
import org.junit.Test

@androidx.media3.common.util.UnstableApi
class SpeechTest{
 @Test fun silentInputDoesNotPass(){
    val gate=VoiceGate()
    repeat(350){assertFalse(gate.accept(ShortArray(320),320))}
    assertEquals(0,gate.voiced)
 }
 @Test fun shortTransientIsNotSpeech(){
    val gate=VoiceGate()
    gate.accept(ShortArray(320){Short.MIN_VALUE},320)
    repeat(55){assertFalse(gate.accept(ShortArray(320),320))}
 }
 @Test fun pauseWithinSentence(){
    val gate=VoiceGate()
    repeat(2){
        repeat(15){assertFalse(gate.accept(ShortArray(320){900},320))}
        repeat(25){assertFalse(gate.accept(ShortArray(320),320))}
    }
    repeat(24){assertFalse(gate.accept(ShortArray(320),320))}
    assertTrue(gate.accept(ShortArray(320),320))
 }
 @Test fun nativeSegments(){
    assertEquals("Please wait.",SpokenWords.parse("0 --> 300 ms\n Please\n\n300 --> 600 ms\n wait."))
    assertTrue(SpokenWords.parse("0 --> 1000 ms\n[noise]").isBlank())
 }
 @Test fun threshold(){
    for(goal in listOf(70,80,90,100)){
        assertTrue(SpokenWords.passed(goal,goal,false))
        assertFalse(SpokenWords.passed(goal-1,goal,true))
    }
    assertFalse(SpokenWords.passed(100,100,true))
 }
 @Test fun compareSpokenSentence(){
    val s=StudyTools.score("I really want to learn English.",SpokenWords.parse("50 --> 1100 ms\nI really want learn English"))
    assertEquals(83,s.percent)
    assertEquals(listOf("to"),s.missing)
 }
}
