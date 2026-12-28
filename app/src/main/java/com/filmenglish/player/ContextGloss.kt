package com.filmenglish.player

import com.filmenglish.player.MainActivity.Cue
import com.filmenglish.player.StudyTools.Phrase
import java.util.Locale

/** Local rules work with the exact token indices used by the subtitle touch handler. */
@androidx.media3.common.util.UnstableApi
internal object ContextGloss {
    data class Reading(
        val meaning: String,
        val type: String,
        val note: String = "",
        val nearby: Boolean = false,
    )

    data class Card(
        val word: Reading?,
        val phrase: Phrase?,
        val alternatives: String = "",
        val explanation: String = "",
    )

    private data class Sense(val gloss: String, val pos: String, val clues: Set<String>)

    private val senses =
        mapOf(
                "bank" to
                    listOf(
                        "kıyı|İsim|river stream shore riverbank creek",
                        "banka|İsim|loan money cash account deposit savings mortgage withdraw",
                    ),
                "light" to
                    listOf(
                        "ışık|İsim|lamp switch dark bulb lights",
                        "hafif|Sıfat|heavy weight bag suitcase carry",
                        "açık renkli|Sıfat|blue green pink brown grey gray",
                    ),
                "right" to
                    listOf(
                        "sağ, sağa|Yön|turn turned street corner left steering",
                        "doğru, haklı|Sıfat|absolutely correct wrong answer",
                        "hak|İsim|legal rights remain vote",
                    ),
                "watch" to
                    listOf(
                        "kol saati|İsim|wrist wearing wear gold strap",
                        "izlemek|Fiil|movie tv game show film television",
                    ),
                "book" to
                    listOf(
                        "kitap|İsim|read reading pages author novel chapter library",
                        "rezervasyon yapmak|Fiil|ticket flight hotel room table reserve",
                    ),
                "match" to
                    listOf(
                        "maç|İsim|team football won score game",
                        "kibrit|İsim|fire candle strike flame",
                    ),
                "cold" to
                    listOf(
                        "soğuk|Sıfat|weather outside winter ice freezing water",
                        "soğuk algınlığı|İsim|caught cough fever sneezing flu",
                    ),
                "fine" to
                    listOf(
                        "para cezası|İsim|pay paid parking speeding penalty",
                        "iyi|Sıfat|okay feeling feel doing",
                    ),
                "train" to
                    listOf(
                        "tren|İsim|station tracks platform catch missed railway",
                        "antrenman yapmak|Fiil|gym competition marathon race",
                    ),
                "change" to
                    listOf(
                        "bozuk para, para üstü|İsim|cash coins keep bill",
                        "değiştirmek|Fiil|clothes mind plans subject password",
                    ),
                "charge" to
                    listOf(
                        "şarj etmek|Fiil|phone battery charger cable",
                        "ücret almak|Fiil|cost extra fee money price",
                    ),
                "mean" to
                    listOf(
                        "kaba, acımasız|Sıfat|rude cruel nasty",
                        "anlamına gelmek, kastetmek|Fiil|meaning exactly word understand",
                    ),
                "left" to
                    listOf(
                        "sol, sola|Yön|turn right side corner",
                        "ayrıldı, gitti|Fiil|yesterday already early ago",
                    ),
                "fair" to
                    listOf(
                        "adil|Sıfat|justice equal unfair rules chance",
                        "panayır|İsim|county rides carnival",
                    ),
                "bat" to
                    listOf("yarasa|İsim|cave flying vampire wings", "sopa|İsim|baseball hit ball"),
                "bark" to
                    listOf("havlamak|Fiil|dogs dog puppy", "ağaç kabuğu|İsim|tree trunk wood"),
                "fall" to
                    listOf(
                        "sonbahar|İsim|spring summer winter autumn leaves",
                        "düşmek|Fiil|stairs careful trip slip",
                    ),
                "key" to
                    listOf(
                        "anahtar|İsim|door lock car lost",
                        "tuş|İsim|keyboard press enter piano",
                    ),
                "ring" to
                    listOf("yüzük|İsim|wedding diamond finger", "çalmak|Fiil|phone bell doorbell"),
            )
            .mapValues { (_, rows) ->
                rows.map { raw ->
                    val parts = raw.split('|')
                    Sense(parts[0], parts[1], parts[2].split(' ').toSet())
                }
            }

    private fun words(s: String) =
        StudyTools.token
            .findAll(s)
            .map { it.value.lowercase(Locale.ROOT).replace('’', '\'') }
            .toList()

    fun neighbours(cues: List<Cue>, cue: Cue?): List<String> {
        if (cue == null) return emptyList()
        val i = cues.indexOf(cue)
        if (i < 0) return emptyList()
        return listOfNotNull(
            cues.getOrNull(i - 1)?.takeIf { cue.start - it.end in 0..2500L }?.text,
            cues.getOrNull(i + 1)?.takeIf { it.start - cue.end in 0..2500L }?.text,
        )
    }

    fun resolve(
        source: String,
        hit: Int,
        english: Boolean,
        near: List<String> = emptyList(),
        paired: String = "",
    ): Card {
        val t = StudyTools.token.findAll(source).toList()
        if (hit !in t.indices) return Card(null, null)
        val w = words(source)
        val key = w[hit]
        fun boundary(j: Int) =
            source.substring(t[j].range.last + 1, t[j + 1].range.first).any { it in ".!?;:,…" }
        var lo = hit
        var hi = hit
        while (lo > 0 && !boundary(lo - 1)) lo--
        while (hi < w.lastIndex && !boundary(hi)) hi++
        val clause = source.substring(t[lo].range.first, t[hi].range.last + 1)
        val basic =
            StudyTools.phrase(clause, hit - lo)?.let {
                it.copy(first = it.first + lo, last = it.last + lo)
            }
        if (!english) {
            val tr = StudyTools.sense(clause, hit - lo)
            return Card(tr?.let { Reading(it, "Bağlam önerisi") }, basic)
        }
        fun at(i: Int) = if (i in lo..hi) w[i] else ""
        val prev = at(hit - 1)
        val next = at(hit + 1)
        val likes = setOf("like", "likes", "liked", "liking")
        val subjects =
            setOf(
                "i",
                "you",
                "we",
                "he",
                "she",
                "it",
                "they",
                "who",
                "don't",
                "doesn't",
                "didn't",
                "really",
                "also",
                "still",
                "never",
                "not",
                "to",
            )
        val altLike =
            "like · Fiil — sevmek, beğenmek\nlike · Edat — gibi\nwould like · Kibar istek — istemek"
        fun verbBefore(i: Int): Boolean {
            val j = if (at(i - 1) == "just") i - 2 else i - 1
            if (
                at(j) == "it" &&
                    at(j - 1) in
                        setOf(
                            "do",
                            "did",
                            "doing",
                            "does",
                            "say",
                            "said",
                            "made",
                            "make",
                            "treat",
                            "treated",
                            "someone",
                            "people",
                            "told",
                            "want",
                            "leave",
                            "left",
                        )
            )
                return false
            return at(j) in subjects
        }
        val k =
            (lo..hi)
                .filter { at(it) == "like" && kotlin.math.abs(it - hit) <= 3 }
                .minByOrNull { kotlin.math.abs(it - hit) }
        if (k != null) {
            val a = at(k - 1)
            val b = at(k + 1)
            val prior = at(k - 2)
            val q = source.substring(t[hi].range.last + 1).trimStart().startsWith("?")
            var word = Reading("gibi", "Edat")
            var note = ""
            val expression =
                when {
                    a == "just" && b in setOf("that", "this") && !verbBefore(k) && k + 1 == hi -> {
                        word = Reading("gibi, bu şekilde", "Edat")
                        val question = b == "that" && q && k - 1 == lo
                        note =
                            if (question)
                                "Bir şeyin bu kadar kolay ya da aniden olmasına duyulan şaşkınlığı anlatabilir."
                            else "Bir şeyin nasıl yapıldığını veya ne kadar ani olduğunu anlatır."
                        Phrase(
                            k - 1,
                            k + 1,
                            when {
                                question -> "Öylece mi? / Bu kadar mı?"
                                b == "this" -> "tam böyle"
                                else -> "öylece, bir anda"
                            },
                        )
                    }
                    a in
                        setOf("would", "i'd", "you'd", "we'd", "they'd", "he'd", "she'd", "it'd") ||
                        prior == "would" && a in subjects -> {
                        word = Reading("istemek, arzu etmek", "Fiil", "Kibar bir istek bildirir.")
                        Phrase(
                            if (prior == "would" && a in subjects) k - 2 else k - 1,
                            if (b == "to") k + 1 else k,
                            "kibarca istemek",
                        )
                    }
                    a in
                        setOf(
                            "look",
                            "looks",
                            "looked",
                            "looking",
                            "sound",
                            "sounds",
                            "sounded",
                            "smell",
                            "smells",
                            "taste",
                            "tastes",
                            "seem",
                            "seems",
                        ) -> {
                        val gloss =
                            when {
                                a.startsWith("look") -> "benzemek, gibi görünmek"
                                a.startsWith("sound") -> "kulağa … gibi gelmek"
                                a.startsWith("smell") -> "… gibi kokmak"
                                a.startsWith("taste") -> "tadı … gibi olmak"
                                else -> "… gibi görünmek"
                            }
                        Phrase(k - 1, k, gloss)
                    }
                    a in setOf("feel", "feels", "felt", "feeling") -> {
                        val desire =
                            (b.endsWith("ing") &&
                                b !in setOf("something", "nothing", "everything", "anything")) ||
                                b in setOf("coffee", "tea", "pizza", "ice") ||
                                b in setOf("a", "an", "some") &&
                                    at(k + 2) in
                                        setOf(
                                            "break",
                                            "drink",
                                            "walk",
                                            "nap",
                                            "coffee",
                                            "tea",
                                            "pizza",
                                            "food",
                                            "water",
                                            "snack",
                                            "swim",
                                            "beer",
                                        )
                        val meaning =
                            if (desire) "canı … istemek" else "… gibi hissetmek, … gibi gelmek"
                        word = Reading(meaning, "Kalıp içinde")
                        Phrase(k - 1, k, meaning)
                    }
                    (a in setOf("what's", "what’s") ||
                        prior == "what's" ||
                        at(k - 3) == "what" && prior in setOf("is", "are", "was", "were")) &&
                        k == hi -> {
                        word = Reading("nasıl", "Soru kalıbı")
                        Phrase(
                            if (a == "what's") k - 1 else if (prior == "what's") k - 2 else k - 3,
                            k,
                            "nasıl bir şey?",
                        )
                    }
                    a == "just" && !verbBefore(k) -> Phrase(k - 1, k, "tıpkı … gibi")
                    b in setOf("this", "that") &&
                        !verbBefore(k) &&
                        k + 1 == hi &&
                        a in
                            setOf(
                                "it",
                                "me",
                                "him",
                                "her",
                                "them",
                                "act",
                                "talk",
                                "speak",
                                "go",
                                "do",
                                "",
                            ) -> {
                        word = Reading("gibi, bu şekilde", "Edat")
                        Phrase(k, k + 1, if (b == "this") "böyle" else "öyle")
                    }
                    else -> null
                }
            if (expression != null && hit in expression.first..expression.last)
                return Card(
                    if (hit == k) word else null,
                    expression,
                    if (hit == k) altLike else "",
                    note.ifBlank { word.note },
                )
        }
        if (key in likes) {
            val r =
                when {
                    key == "like" &&
                        prev in setOf("was", "were", "be", "am", "i'm", "he's", "she's") &&
                        source.substring(t[hit].range.last + 1).trimStart().firstOrNull() in
                            listOf(',', '“', '"') ->
                        Reading(
                            "şöyle dedim / dedi",
                            "Konuşma dili",
                            "Birinin sözünü veya tepkisini aktarıyor.",
                        )
                    key == "like" && next.firstOrNull()?.isDigit() == true && !verbBefore(hit) ->
                        Reading("yaklaşık, aşağı yukarı", "Zarf")
                    key != "like" || verbBefore(hit) -> Reading("sevmek, beğenmek", "Fiil")
                    prev in
                        setOf(
                            "is",
                            "was",
                            "are",
                            "were",
                            "be",
                            "run",
                            "runs",
                            "walk",
                            "walks",
                            "sing",
                            "talk",
                            "act",
                            "dance",
                            "fight",
                            "fly",
                            "flies",
                            "exactly",
                            "nothing",
                            "people",
                            "someone",
                            "something",
                            "more",
                        ) -> Reading("gibi", "Edat")
                    else -> null
                }
            val fallback =
                if (r == null && "gibi" in words(paired))
                    Reading("gibi", "Edat", "Türkçe altyazıdan çıkarılan olası anlam.", true)
                else r
            return Card(fallback, basic, altLike)
        }
        val entries = senses[key].orEmpty()
        val alternatives = entries.joinToString("\n") { "${it.pos} · ${it.gloss}" }
        fun matches(list: List<String>) = entries.filter { e -> list.any { it in e.clues } }
        val local = matches(w.subList(maxOf(lo, hit - 5), minOf(hi + 1, hit + 6)))
        val other = if (local.isEmpty()) matches(near.flatMap { words(it) }) else emptyList()
        val parallel = words(paired)
        val aligned =
            entries.filter { e ->
                e.gloss.split(", ").any { g ->
                    g.length >= 4 &&
                        parallel.any { it == g || it.startsWith(g) && it.length <= g.length + 3 }
                }
            }
        val chosen = local.singleOrNull() ?: aligned.singleOrNull() ?: other.singleOrNull()
        val r =
            when {
                key == "right" && prev in setOf("you're", "absolutely", "that's") ->
                    Reading("haklı, doğru", "Sıfat")
                key == "right" && next == "now" -> Reading("tam, hemen", "Zarf")
                key == "left" && prev in setOf("i", "he", "she", "we", "they") ->
                    Reading("ayrıldı, bıraktı", "Fiil")
                key == "book" && prev in setOf("a", "the", "my", "this", "your") ->
                    Reading("kitap", "İsim")
                key == "watch" && prev in setOf("a", "my", "your", "his", "her") ->
                    Reading("kol saati", "İsim")
                chosen != null ->
                    Reading(
                        chosen.gloss,
                        chosen.pos,
                        when {
                            chosen in local -> ""
                            chosen in aligned -> "Türkçe altyazıdan çıkarılan olası anlam."
                            else -> "Yakın repliklerden çıkarılan olası anlam."
                        },
                        chosen !in local,
                    )
                else -> null
            }
        return Card(r, basic, alternatives)
    }
}
