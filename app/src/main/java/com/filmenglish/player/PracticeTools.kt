package com.filmenglish.player

import android.content.SharedPreferences
import com.filmenglish.player.MainActivity.Cue
import kotlin.math.roundToInt

internal enum class Lesson(val title: String) {
    NORMAL("Konuş ve değerlendir"),
    DUB("Dublaj"),
    ROLE("Karşılıklı diyalog"),
    FADE("Kademeli altyazı"),
    HARD("Zorlandığım cümleler"),
    FLOW("Kesintisiz Shadowing"),
}

@androidx.media3.common.util.UnstableApi
internal object PracticeTools {
    fun prompt(text: String, round: Int): String {
        if (round >= 3) return "Metinsiz tekrar"
        var i = 0
        return StudyTools.token.replace(text) { m ->
            val n = i++
            if (round == 1 && n % 3 == 1 || round == 2 && n % 3 != 0) "____" else m.value
        }
    }

    fun eligible(c: Cue) =
        c.end - c.start in 1..23000L && StudyTools.token.findAll(c.text).take(257).count() in 1..256

    fun key(c: Cue) = "${c.start}|${c.text}"

    fun folder(uri: String) = "voice.hard." + PipelineRules.digest(uri)

    fun mark(prefs: SharedPreferences, folder: String, c: Cue, ok: Boolean) {
        val entries = prefs.getStringSet(folder, emptySet()).orEmpty().toMutableSet()
        val changed = if (ok) entries.remove(key(c)) else entries.add(key(c))
        if (changed) prefs.edit().putStringSet(folder, entries).apply()
    }

    fun nextAction(
        mode: Lesson,
        ok: Boolean,
        round: Int,
        retries: Int,
        auto: Boolean,
        retry: Boolean,
        more: Boolean,
    ): String =
        when {
            mode == Lesson.FADE && round < 3 -> "fade"
            mode == Lesson.ROLE || mode == Lesson.FLOW -> if (more) "next" else "end"
            !ok && retry && retries < 3 -> "retry"
            ok && auto && more -> "next"
            else -> "stop"
        }
}

internal class Rhythm {
    var first = -1
        private set

    var end = 0
        private set

    var pauses = 0
        private set

    var pauseSamples = 0
        private set

    private var total = 0

    fun add(count: Int, voice: Boolean) {
        if (voice) {
            if (first < 0) first = total
            else if (total - end >= 4800) {
                pauses++
                pauseSamples += total - end
            }
            end = total + count
        }
        total += count
    }

    val ms
        get() = if (first < 0) 0 else (end - first) / 16

    fun rate(words: Int) = if (ms < 1) 0 else (words * 60000.0 / ms).roundToInt()

    fun similarity(target: Long) =
        if (ms < 1 || target <= 0) 0
        else (100.0 * minOf(ms.toLong(), target) / maxOf(ms.toLong(), target)).roundToInt()

    fun summary(words: Int, target: Long): String {
        fun sec(ms: Long) =
            String.format(java.util.Locale.forLanguageTag("tr-TR"), "%.2f", ms / 1000.0)
        return "Konuşma ${sec(ms.toLong())} sn  ·  Replik ${sec(target)} sn\n${rate(words)} kelime/dk  ·  Süre uyumu %${similarity(target)}\n$pauses duraklama · ${sec(pauseSamples/16L)} sn"
    }
}
