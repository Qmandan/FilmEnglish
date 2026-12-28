package com.filmenglish.player

import java.util.Locale
import kotlin.math.roundToInt

/** The indices are the same token offsets as in the word-selection dialog. */
@androidx.media3.common.util.UnstableApi
internal object StudyTools {
    val token = Regex("""[\p{L}\p{M}\p{N}]+(?:['’–-][\p{L}\p{M}\p{N}]+)*""")

    data class Phrase(val first: Int, val last: Int, val meaning: String)

    private fun norm(word: String) = word.lowercase(Locale.ROOT).replace('’', '\'')

    private fun words(text: String) = token.findAll(text).map { norm(it.value) }.toList()

    // Inflected forms are limited to verbs at the beginning of a candidate.
    private val base =
        mapOf(
            "got" to "get",
            "gotten" to "get",
            "getting" to "get",
            "gets" to "get",
            "ran" to "run",
            "running" to "run",
            "runs" to "run",
            "went" to "go",
            "going" to "go",
            "came" to "come",
            "comes" to "come",
            "coming" to "come",
            "taken" to "take",
            "took" to "take",
            "taking" to "take",
            "takes" to "take",
            "gave" to "give",
            "given" to "give",
            "giving" to "give",
            "figured" to "figure",
            "figuring" to "figure",
            "looked" to "look",
            "looking" to "look",
            "looks" to "look",
            "turned" to "turn",
            "turning" to "turn",
            "putting" to "put",
            "made" to "make",
            "making" to "make",
            "found" to "find",
            "finding" to "find",
            "picked" to "pick",
            "picking" to "pick",
            "broke" to "break",
            "broken" to "break",
            "kept" to "keep",
            "held" to "hold",
            "worked" to "work",
            "working" to "work",
            "showed" to "show",
            "grew" to "grow",
            "brought" to "bring",
            "ended" to "end",
            "fell" to "fall",
            "woke" to "wake",
        )
    private val patterns =
        listOf(
                "as a matter of fact|aslında",
                "as soon as possible|mümkün olan en kısa sürede",
                "as soon as|… olur olmaz",
                "as long as|… olduğu sürece",
                "by the way|bu arada",
                "at the end of the day|günün sonunda, sonuçta",
                "in the middle of|… ortasında",
                "in front of|… önünde",
                "on the other hand|öte yandan",
                "in order to|… yapmak için",
                "once in a while|arada bir",
                "out of the blue|birdenbire",
                "a piece of cake|çok kolay bir iş",
                "no matter what|ne olursa olsun",
                "all of a sudden|aniden",
                "of course|elbette",
                "what if|ya … olursa",
                "how about|… ne dersin",
                "would you mind|sakıncası var mı",
                "i'd rather|tercih ederim",
                "i mean|yani",
                "i have no idea|hiçbir fikrim yok",
                "used to|eskiden … yapardı",
                "have to|zorunda olmak",
                "supposed to|… yapması beklenmek",
                "right now|hemen şimdi",
                "never mind|boş ver",
                "no way|asla, imkânsız",
                "take care of|ilgilenmek, bakımını yapmak",
                "take care|kendine iyi bak",
                "take it easy|sakin ol",
                "take off|havalanmak, çıkarmak",
                "take over|devralmak",
                "take a look|göz atmak",
                "give up|vazgeçmek",
                "give it up|vazgeçmek, alkışlamak",
                "look forward to|dört gözle beklemek",
                "look after|bakmak, ilgilenmek",
                "look for|aramak",
                "look into|araştırmak",
                "look up|araştırmak, yukarı bakmak",
                "look out|dikkat etmek",
                "come up with|bir fikir bulmak",
                "come on|hadi",
                "come back|geri gelmek",
                "come across|rastlamak",
                "run out of|tüketmek, bitirmek",
                "run into|rastlamak, çarpmak",
                "run away|kaçmak",
                "get rid of|kurtulmak",
                "get along with|iyi geçinmek",
                "get over|atlatmak",
                "get out of|… dışına çıkmak",
                "get back|geri dönmek",
                "get up|kalkmak",
                "get away with|yanına kâr kalmak",
                "get in touch|iletişime geçmek",
                "put up with|katlanmak",
                "put off|ertelemek",
                "put on|giymek, takmak",
                "find out|öğrenmek, ortaya çıkarmak",
                "work out|çözmek, egzersiz yapmak",
                "figure out|çözmek, anlamak",
                "figure it out|işin içinden çıkmak",
                "make sense|mantıklı gelmek",
                "make sure|emin olmak",
                "make up|uydurmak, barışmak",
                "turn out|ortaya çıkmak",
                "turn off|kapatmak",
                "turn on|açmak",
                "turn down|reddetmek, sesini kısmak",
                "pick up|almak, gidip almak",
                "hold on|beklemek, tutunmak",
                "hang on|beklemek",
                "keep going|devam etmek",
                "go on|devam etmek",
                "go back|geri dönmek",
                "break down|bozulmak, çökmek",
                "break up|ayrılmak",
                "show up|çıkagelmek",
                "grow up|büyümek",
                "bring up|konu açmak, yetiştirmek",
                "end up|sonunda … olmak",
                "fall apart|dağılmak",
                "wake up|uyanmak",
                "calm down|sakinleşmek",
                "bir şekilde|somehow",
                "en azından|at least",
                "bu arada|by the way",
                "ne olursa olsun|no matter what",
                "göz atmak|take a look",
                "hiçbir fikrim yok|I have no idea",
            )
            .map { words(it.substringBefore('|')) to it.substringAfter('|') }
            .sortedByDescending { it.first.size }

    fun phrase(source: String, hit: Int): Phrase? {
        val tokens = token.findAll(source).toList()
        if (hit !in tokens.indices) return null
        val w = tokens.map { norm(it.value) }
        for ((p, gloss) in patterns) {
            for (a in maxOf(0, hit - p.lastIndex)..minOf(hit, w.size - p.size)) {
                if (p.indices.all { k -> w[a + k] == p[k] || k == 0 && base[w[a]] == p[k] }) {
                    val b = a + p.lastIndex
                    if (
                        source.substring(tokens[a].range.first, tokens[b].range.last + 1).none {
                            it in ".!?;:"
                        }
                    )
                        return Phrase(a, b, gloss)
                }
            }
        }
        return null
    }

    // Show a suggested sense only when an explicit context clue is present.
    fun sense(text: String, hit: Int): String? {
        val w = words(text)
        if (hit !in w.indices) return null
        val near = w.subList(maxOf(0, hit - 5), minOf(w.size, hit + 6))
        fun has(vararg keys: String) = keys.any { it in near }
        return when (w[hit]) {
            "bank" ->
                when {
                    has("river", "stream", "shore", "water") -> "kıyı"
                    has("money", "account", "loan", "deposit", "cash") -> "banka"
                    else -> null
                }
            "right" ->
                when {
                    has("turn", "turned", "left", "street") -> "sağ, sağa"
                    has("you're", "are", "absolutely", "that's", "correct") -> "doğru, haklı"
                    else -> null
                }
            "light" ->
                when {
                    has("heavy", "bag", "weight", "carry") -> "hafif"
                    has("switch", "lamp", "dark", "off", "on") -> "ışık"
                    else -> null
                }
            "book" ->
                if (has("ticket", "flight", "hotel", "room", "table")) "rezervasyon yapmak"
                else null
            "watch" -> if (has("wrist", "wear", "wearing", "gold")) "kol saati" else null
            "match" -> if (has("game", "team", "won", "football")) "maç" else null
            "mean" -> if (has("cruel", "rude", "him", "her", "being")) "kaba, acımasız" else null
            "left" -> if (has("turn", "right", "side")) "sol, sola" else null
            "yüz" -> if (has("lira", "dolar", "bin", "milyon")) "hundred" else null
            "çay" -> if (has("içmek", "içelim", "bardak", "sıcak")) "tea" else null
            else -> null
        }
    }

    data class Score(val percent: Int, val missing: List<String>, val extra: List<String>)

    fun score(answer: String, typed: String): Score {
        fun clean(s: String) = words(s).take(256).map { it.replace("'", "") }
        val a = clean(answer)
        val b = clean(typed)
        val d = Array(a.size + 1) { x -> IntArray(b.size + 1) { y -> if (x == 0) y else x } }
        for (x in 1..a.size) for (y in 1..b.size) {
            d[x][y] =
                minOf(
                    d[x - 1][y] + 1,
                    d[x][y - 1] + 1,
                    d[x - 1][y - 1] + if (a[x - 1] == b[y - 1]) 0 else 1,
                )
        }
        val missing = mutableListOf<String>()
        val extra = mutableListOf<String>()
        var x = a.size
        var y = b.size
        while (x > 0 || y > 0) {
            when {
                x > 0 && y > 0 && a[x - 1] == b[y - 1] -> {
                    x--
                    y--
                }
                x > 0 && y > 0 && d[x][y] == d[x - 1][y - 1] + 1 -> {
                    missing.add(a[--x])
                    extra.add(b[--y])
                }
                x > 0 && d[x][y] == d[x - 1][y] + 1 -> missing.add(a[--x])
                else -> extra.add(b[--y])
            }
        }
        val pct =
            ((1.0 - d[a.size][b.size].toDouble() / maxOf(1, a.size, b.size)) * 100).roundToInt()
        return Score(pct, missing.reversed(), extra.reversed())
    }

    // The subtitle tracks are ordered by media time. Walk them once per search window.
    fun pairCues(
        primary: List<MainActivity.Cue>,
        secondary: List<MainActivity.Cue>,
    ): Map<MainActivity.Cue, String> {
        val result = mutableMapOf<MainActivity.Cue, String>()
        var start = 0
        for (c in primary) {
            while (start < secondary.size && secondary[start].end <= c.start) start++
            var i = start
            val matches = ArrayList<String>()
            while (i < secondary.size && secondary[i].start < c.end) {
                if (secondary[i].end > c.start) matches.add(secondary[i].text)
                i++
            }
            if (matches.isNotEmpty()) result[c] = matches.joinToString(" ")
        }
        return result
    }

    fun showTranslation(mode: Int, paused: Boolean, ageMs: Long, hasEnglish: Boolean): Boolean =
        !hasEnglish || mode == 0 || paused || (mode == 1 && ageMs >= 1500)
}
