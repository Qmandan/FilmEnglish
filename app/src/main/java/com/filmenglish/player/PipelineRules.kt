package com.filmenglish.player

import com.filmenglish.player.MainActivity.Cue
import java.security.MessageDigest

@androidx.media3.common.util.UnstableApi
internal object PipelineRules {
    fun digest(value: String) =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString(
            ""
        ) {
            "%02x".format(it.toInt() and 255)
        }

    fun workers(cpu: Int, thermal: Int, playing: Boolean): Int =
        minOf(
            cpu.coerceAtLeast(1),
            when {
                thermal >= 2 -> 2
                playing || thermal == 1 -> 3
                else -> 4
            },
        )

    fun groupEnd(source: List<Cue>, start: Int): Int {
        var n = start + 1
        while (n < source.size && n - start < 3) {
            val last = source[n - 1]
            val next = source[n]
            if (
                last.text.trim().lastOrNull() in listOf('.', '!', '?') ||
                    next.start - last.end !in 0L..700L ||
                    next.end - source[start].start > 12000L
            )
                break
            n++
        }
        return n
    }

    fun resumeTranslation(raw: String, source: List<Cue>): List<Cue> {
        if (raw.isEmpty()) return emptyList()
        val tag = raw.substringBefore('\n')
        val tr = AiSrt.parse(raw.substringAfter('\n', ""))
        if (
            tr.isEmpty() ||
                tr.size > source.size ||
                tr.indices.any { tr[it].start != source[it].start || tr[it].end != source[it].end }
        )
            return emptyList()
        val expected =
            if (tag.startsWith("v5:")) "v5:" + digest(AiSrt.encode(source.take(tr.size)))
            else digest(AiSrt.encode(source)) // accept V4.1 checkpoints
        return if (tag == expected) tr else emptyList()
    }

    fun samePrefix(old: List<Cue>, next: List<Cue>): Int {
        var i = 0
        while (i < old.size && i < next.size && old[i] == next[i]) i++
        return i
    }

    fun timing(elapsed: Long, processed: Long, total: Long): Long? =
        if (processed <= 0L || total <= 0L || elapsed <= 0L) null
        else ((total - processed).coerceAtLeast(0).toDouble() * elapsed / processed).toLong()
}
