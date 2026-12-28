package com.filmenglish.player

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.filmenglish.player.MainActivity.Cue
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.*
import java.io.Closeable
import java.io.File
import java.util.concurrent.*

@androidx.media3.common.util.UnstableApi
object TurkishSubtitle {
    fun file(context: Context, uri: Uri) =
        File(FullSubtitle.file(context, uri).path.removeSuffix(".en.srt") + ".tr.srt")

    /** One translator, at most one immutable input snapshot in flight. */
    internal class Stream(
        private val context: Context,
        uri: Uri,
        private val cancelled: () -> Boolean,
        private val localTranslator: ((String) -> String)? = null,
        private val publish: (List<Cue>, Int) -> Unit,
    ) : Closeable {
        private val target = file(context, uri)
        private val checkpoint = File(target.path + ".checkpoint")
        private val executor = Executors.newSingleThreadExecutor()
        private var previous: Future<*>? = null
        @Volatile private var failure: Exception? = null
        private val client by lazy {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH)
                    .setTargetLanguage(TranslateLanguage.TURKISH)
                    .build()
            )
        }
        private var started = false
        private var source = emptyList<Cue>()
        private val result = ArrayList<Cue>()
        private val cache =
            object : LinkedHashMap<String, String>(256, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) =
                    size > 512
            }

        private fun checkStop() {
            if (cancelled()) throw CancellationException()
        }

        private fun <T> waitFor(task: Task<T>, seconds: Int): T {
            repeat(seconds) {
                checkStop()
                try {
                    return Tasks.await(task, 1, TimeUnit.SECONDS)
                } catch (_: TimeoutException) {
                    /* check cancellation before waiting again */
                }
            }
            throw TimeoutException("Çeviri zaman aşımı. Hazır bölümler kaydedildi.")
        }

        private fun translate(value: String): String =
            cache.getOrPut(value) {
                (localTranslator?.invoke(value) ?: waitFor(client.translate(value), 60)).trim()
            }

        private fun save() {
            if (result.isEmpty()) return
            val hash = PipelineRules.digest(AiSrt.encode(source.take(result.size)))
            AiSrt.write(checkpoint, "v5:$hash\n" + AiSrt.encode(result))
            publish(result.toList(), source.size)
        }

        private fun process(next: List<Cue>, final: Boolean) {
            checkStop()
            if (next.isEmpty()) return
            if (!started) {
                started = true
                val saved =
                    runCatching {
                            AtomicFile(checkpoint).openRead().bufferedReader().use { it.readText() }
                        }
                        .getOrDefault("")
                result.addAll(PipelineRules.resumeTranslation(saved, next))
                if (result.isNotEmpty()) publish(result.toList(), next.size)
                if (localTranslator == null)
                    waitFor(client.downloadModelIfNeeded(DownloadConditions.Builder().build()), 900)
            } else {
                val same = PipelineRules.samePrefix(source, next)
                if (result.size > same) result.subList(same, result.size).clear()
            }
            source = next
            var persisted = result.size
            try {
                while (result.size < source.size) {
                    checkStop()
                    if (result.size == persisted || result.size % 6 == 0)
                        AiProtection.awaitSafe(
                            context,
                            cancelled,
                            80 + result.size * 20 / source.size,
                        )
                    val group =
                        source.subList(result.size, PipelineRules.groupEnd(source, result.size))
                    val parts =
                        if (group.size > 1 && group.none { "|||" in it.text })
                            translate(group.joinToString(" ||| ") { it.text }).split("|||").map {
                                it.trim()
                            }
                        else emptyList()
                    val texts =
                        if (parts.size == group.size && parts.all { it.isNotBlank() }) parts
                        else group.map { translate(it.text) }
                    check(texts.all { it.isNotBlank() }) { "Boş çeviri. Cümle ${result.size+1}" }
                    group.forEachIndexed { i, c -> result.add(c.copy(text = texts[i])) }
                    if (result.size - persisted >= 16 || result.size <= 3 && persisted == 0) {
                        save()
                        persisted = result.size
                    }
                }
            } finally {
                if (persisted != result.size) save()
            }
            if (final) {
                checkStop()
                AiSrt.write(target, AiSrt.encode(result))
                AtomicFile(checkpoint).delete()
            }
        }

        fun schedule(input: List<Cue>) {
            if (input.isEmpty() || failure != null) return
            // Coalesce updates while ML Kit is busy. finish() always drains the newest full list.
            if (previous?.isDone == false) return
            previous?.get()
            if (failure != null) return
            previous =
                executor.submit {
                    try {
                        process(input, false)
                    } catch (e: Exception) {
                        failure = e
                    }
                }
        }

        fun finish(input: List<Cue>): List<Cue> {
            require(input.isNotEmpty()) { "İngilizce altyazı bulunamadı" }
            previous?.get()
            failure?.let { throw it }
            try {
                return executor
                    .submit(
                        Callable {
                            process(input, true)
                            result.toList()
                        }
                    )
                    .get()
            } catch (e: ExecutionException) {
                throw (e.cause as? Exception ?: e)
            }
        }

        override fun close() {
            executor.shutdown()
            try {
                previous?.get()
            } finally {
                if (started && localTranslator == null) client.close()
            }
        }
    }
}
