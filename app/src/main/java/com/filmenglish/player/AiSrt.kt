package com.filmenglish.player

import android.util.AtomicFile
import java.io.File

@androidx.media3.common.util.UnstableApi
object AiSrt {
    private val pattern =
        Regex("(\\d{2,}:\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{2,}:\\d{2}:\\d{2}[,.]\\d{3})")

    private fun ms(v: String): Long {
        val a = v.split(':', ',', '.').map { it.toLong() }
        return ((a[0] * 60 + a[1]) * 60 + a[2]) * 1000 + a[3]
    }

    private fun stamp(ms: Long): String {
        fun two(n: Long) = n.toString().padStart(2, '0')
        return two(ms / 3600000) +
            ":" +
            two(ms / 60000 % 60) +
            ":" +
            two(ms / 1000 % 60) +
            "," +
            (ms % 1000).toString().padStart(3, '0')
    }

    fun encode(cues: List<MainActivity.Cue>) = buildString {
        cues.forEachIndexed { i, c ->
            append(i + 1).append('\n').append(stamp(c.start)).append(" --> ").append(stamp(c.end))
            append('\n').append(c.text).append("\n\n")
        }
    }

    fun parse(raw: String): List<MainActivity.Cue> =
        raw.replace("\r", "").split(Regex("\\n\\s*\\n")).mapNotNull { b ->
            val m = pattern.find(b) ?: return@mapNotNull null
            val a = ms(m.groupValues[1])
            val e = ms(m.groupValues[2])
            val t = b.substring(m.range.last + 1).trim()
            if (e > a && t.isNotBlank()) MainActivity.Cue(a, e, t) else null
        }

    fun read(f: File): List<MainActivity.Cue> =
        if (f.isFile || File(f.path + ".bak").isFile)
            parse(AtomicFile(f).openRead().bufferedReader().use { it.readText() })
        else emptyList()

    fun write(f: File, value: String) {
        f.parentFile?.mkdirs()
        val a = AtomicFile(f)
        val out = a.startWrite()
        try {
            out.write(value.toByteArray(Charsets.UTF_8))
            a.finishWrite(out)
        } catch (e: Exception) {
            a.failWrite(out)
            throw e
        }
    }
}
