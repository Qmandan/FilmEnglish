package com.filmenglish.player

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CancellationException

@androidx.media3.common.util.UnstableApi
object FullSubtitle {
    private const val BLOCK = 480000
    private const val OVERLAP = 32000

    private fun key(uri: Uri) =
        MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray()).joinToString("") {
            "%02x".format(it.toInt() and 255)
        }

    fun file(context: Context, uri: Uri) =
        File(File(context.filesDir, "ai_subtitles"), key(uri) + ".en.srt")

    private fun write(file: File, value: String) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(value.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    internal fun canResume(oldModel: String, newModel: String, previous: Int?, trackIndex: Int?) =
        oldModel == newModel && previous == trackIndex && trackIndex != null

    fun run(
        context: Context,
        uri: Uri,
        model: File,
        duration: Long,
        cancelled: () -> Boolean,
        trackIndex: Int? = null,
        snapshot: (List<MainActivity.Cue>) -> Unit = {},
        progress: (Long, Int) -> Unit,
    ): File {
        val target = file(context, uri)
        val partial = File(target.path + ".partial")
        val checkpoint = File(target.path + ".checkpoint")
        ModelDownloader.verify(context, model, cancelled)
        val modelFile = File(target.path + ".model")
        val oldModel = if (modelFile.isFile) modelFile.readText() else "ggml-small.en-q5_1.bin"
        val channelFile = File(target.path + ".audio-track")
        val previous = if (channelFile.isFile) channelFile.readText().toIntOrNull() else null
        if (!canResume(oldModel, model.name, previous, trackIndex)) {
            AtomicFile(checkpoint).delete()
            AtomicFile(partial).delete()
        }
        write(modelFile, model.name)
        write(channelFile, trackIndex?.toString().orEmpty())
        // Checkpoint contains the processed block count and SRT in one atomic transaction.
        val version = File(target.path + ".window-v2")
        if (!version.isFile) {
            for (f in listOf(partial, checkpoint)) for (suffix in listOf("", ".bak", ".new")) File(
                    f.path + suffix
                )
                .delete()
            write(version, "2")
        }
        val saved =
            if (checkpoint.exists() || File(checkpoint.path + ".bak").exists())
                AtomicFile(checkpoint).openRead().bufferedReader().use { it.readText() }
            else ""
        val skip = saved.substringBefore('\n').toIntOrNull() ?: 0
        val srt = StringBuilder(if (skip > 0) saved.substringAfter('\n', "") else "")

        val cues = AiSrt.parse(srt.toString()).toMutableList()
        var number = cues.size
        if (number > 0) snapshot(cues.toList())
        if (skip == 0) progress(0L, 0)
        var blockIndex = 0
        var used = 0
        var startUs = 0L
        val pcm = ShortArray(BLOCK)
        val pattern = Regex("(?m)^(\\d+) --> (\\d+) ms\\r?\\n")
        var handle = 0L
        var retained = 0
        fun flush(keepOverlap: Boolean = false) {
            if (used <= retained) {
                used = 0
                retained = 0
                return
            }
            if (cancelled()) throw CancellationException()
            blockIndex++
            val endMs = startUs / 1000 + used * 1000L / 16000
            if (blockIndex > skip) {
                AiProtection.awaitSafe(
                    context,
                    cancelled,
                    if (duration > 0) (endMs * 80 / duration).toInt() else 0,
                )
                val raw =
                    if (AiProtection.silent(pcm, used)) ""
                    else {
                        if (handle == 0L) {
                            handle = WhisperBridge.nativeOpen(model.absolutePath)
                            check(handle != 0L) { "Whisper modeli açılamadı" }
                        }
                        val input = if (used == BLOCK) pcm else pcm.copyOf(used)
                        val threads = AiProtection.workers(context)
                        if (model.name.startsWith("ggml-small."))
                            WhisperBridge.nativeRun(handle, input, threads).toString(Charsets.UTF_8)
                        else
                            WhisperBridge.nativeFast(handle, input, threads)
                                .toString(Charsets.UTF_8)
                    }
                val matches = pattern.findAll(raw).toList()
                for ((i, m) in matches.withIndex()) {
                    val a =
                        (startUs / 1000 + m.groupValues[1].toLong()).coerceIn(startUs / 1000, endMs)
                    val b = (startUs / 1000 + m.groupValues[2].toLong()).coerceIn(a, endMs)
                    val text =
                        raw.substring(
                                m.range.last + 1,
                                matches.getOrNull(i + 1)?.range?.first ?: raw.length,
                            )
                            .trim()
                    if (b > a && text.isNotBlank()) {
                        val last = cues.lastOrNull()
                        if (last == null || a >= last.end) cues.add(MainActivity.Cue(a, b, text))
                        else if (b > last.end) {
                            val old = last.text.trim().split(Regex("\\s+"))
                            val fresh = text.split(Regex("\\s+"))
                            fun norm(v: String) =
                                v.lowercase(Locale.ROOT).trim { !it.isLetterOrDigit() }
                            val common =
                                (minOf(old.size, fresh.size) downTo 1).firstOrNull { k ->
                                    old.takeLast(k).map { norm(it) } ==
                                        fresh.take(k).map { norm(it) } &&
                                        (k >= 2 || (k == 1 && norm(fresh.first()).length >= 4))
                                } ?: 0
                            if (common > 0)
                                cues[cues.lastIndex] =
                                    last.copy(
                                        end = b,
                                        text = (old + fresh.drop(common)).joinToString(" "),
                                    )
                            else cues.add(MainActivity.Cue(last.end, b, text))
                        }
                    }
                }
                number = cues.size
                srt.clear()
                srt.append(AiSrt.encode(cues))
                write(checkpoint, "$blockIndex\n$srt")
                if (number > 0) snapshot(cues.toList())
            }
            if (keepOverlap && used == BLOCK) {
                pcm.copyInto(pcm, 0, BLOCK - OVERLAP, BLOCK)
                startUs += (BLOCK - OVERLAP) * 1000000L / 16000
                used = OVERLAP
                retained = OVERLAP
            } else {
                used = 0
                retained = 0
            }
            if (blockIndex >= skip) progress(endMs, number)
            if (cancelled()) throw CancellationException()
        }
        try {
            AudioExtractor.decode(context, uri, Long.MAX_VALUE, cancelled, trackIndex) {
                timestamp,
                data ->
                var offset = 0
                // A real timestamp discontinuity starts a fresh block rather than shifting later
                // cues.
                if (
                    used > 0 &&
                        kotlin.math.abs(timestamp - (startUs + used * 1000000L / 16000)) > 250000
                )
                    flush()
                while (offset < data.size) {
                    if (used == 0)
                        startUs = (timestamp + offset * 1000000L / 16000).coerceAtLeast(0)
                    val n = minOf(BLOCK - used, data.size - offset)
                    data.copyInto(pcm, used, offset, offset + n)
                    used += n
                    offset += n
                    if (used == BLOCK) flush(true)
                }
            }
            flush()
            if (number == 0) {
                AtomicFile(checkpoint).delete()
                error("Konuşma bulunamadı. Ses kanalını kontrol edin veya farklı model seçin.")
            }
            check(blockIndex >= skip) { "Ses kaydı değişmiş. Bu filmin yarım işlemini temizleyin." }
            if (cancelled()) throw CancellationException()
            write(target, srt.toString())
            AtomicFile(checkpoint).delete()
            AtomicFile(partial).delete()
            return target
        } finally {
            if (handle != 0L) WhisperBridge.nativeClose(handle)
        }
    }
}
