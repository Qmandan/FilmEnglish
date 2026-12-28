package com.filmenglish.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.filmenglish.player.MainActivity.Cue
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/** Only application context, files and immutable cue snapshots cross the Activity boundary. */
@androidx.media3.common.util.UnstableApi
internal object AiRun {
    data class State(
        val uri: Uri,
        val message: String,
        val percent: Int = 0,
        val english: List<Cue>? = null,
        val turkish: List<Cue>? = null,
        val enFinal: Boolean = false,
        val trFinal: Boolean = false,
        val done: Boolean = false,
    )

    @Volatile
    var current: State? = null
        private set

    @Synchronized
    fun forget(uri: Uri) {
        if (!AiWorkService.busy && current?.uri == uri) current = null
    }

    @Synchronized
    private fun change(f: (State) -> State) {
        val before = current ?: return
        val after = f(before)
        current = after
        if (before.message != after.message && !after.done)
            AiWorkService.progress(after.percent, after.message)
    }

    fun failed(reason: String) {
        change { it.copy(done = true, message = reason) }
    }

    fun start(
        ctx: Context,
        u: Uri,
        model: File,
        duration: Long,
        track: Int?,
        en: List<Cue>,
        needEn: Boolean,
        needTr: Boolean,
    ) {
        check(!AiWorkService.busy)
        val cancel = AtomicBoolean(false)
        val app = ctx.applicationContext
        current = State(u, if (needEn) "Ses hazırlanıyor…" else "Türkçe modeli hazırlanıyor…")
        try {
            AiWorkService.launch(app, cancel) {
                val started = SystemClock.elapsedRealtime()
                val stop = { cancel.get() }
                val message =
                    try {
                        var english = en
                        val translating =
                            if (needTr)
                                TurkishSubtitle.Stream(app, u, stop) { rows, total ->
                                    change { old ->
                                        val finishing = !needEn || old.enFinal
                                        val p =
                                            if (!finishing) old.percent
                                            else if (needEn) 85 + rows.size * 14 / total
                                            else rows.size * 99 / total
                                        old.copy(
                                            turkish = rows,
                                            percent = p,
                                            message =
                                                if (finishing) "Türkçe · ${rows.size} / $total"
                                                else old.message,
                                        )
                                    }
                                }
                            else null
                        translating.use { stream ->
                            if (needEn) {
                                var first = -1L
                                var from = started
                                val file =
                                    FullSubtitle.run(
                                        app,
                                        u,
                                        model,
                                        duration,
                                        stop,
                                        track,
                                        { rows ->
                                            change { it.copy(english = rows) }
                                            stream?.schedule(rows)
                                        },
                                    ) { ms, count ->
                                        if (first < 0L) {
                                            first = ms
                                            from = SystemClock.elapsedRealtime()
                                        }
                                        val p = (ms * 100 / duration).toInt().coerceIn(0, 99)
                                        val elapsed = SystemClock.elapsedRealtime() - from
                                        val eta =
                                            PipelineRules.timing(
                                                elapsed,
                                                ms - first,
                                                duration - first,
                                            )
                                        val left =
                                            if (eta == null) ""
                                            else " · EN ~${eta/60000} dk ${eta/1000%60} sn"
                                        change {
                                            it.copy(
                                                percent = if (needTr) p * 85 / 100 else p,
                                                message = "İngilizce %$p · $count satır$left",
                                            )
                                        }
                                    }
                                english = AiSrt.read(file)
                                check(english.isNotEmpty()) { "İngilizce SRT boş" }
                                change {
                                    it.copy(
                                        english = english,
                                        enFinal = true,
                                        message =
                                            if (needTr) "Türkçe tamamlanıyor…"
                                            else "İngilizce hazır",
                                    )
                                }
                            }
                            if (stop()) throw CancellationException()
                            if (stream != null) {
                                val tr = stream.finish(english)
                                change { it.copy(turkish = tr, trFinal = true) }
                            }
                        }
                        val elapsed = SystemClock.elapsedRealtime() - started
                        val profile =
                            if (needEn) model.name.substringAfter("ggml-").substringBefore("-q")
                            else "Sadece çeviri"
                        val report =
                            "$profile · Bu oturum ${elapsed/60000} dk ${elapsed/1000%60} sn · EN ${english.size}" +
                                if (needTr) " · TR ${current?.turkish?.size}" else ""
                        app.getSharedPreferences("settings", 0)
                            .edit()
                            .putString("$u::aiReport", report)
                            .apply()
                        "Hazır · $report"
                    } catch (e: Exception) {
                        if (stop()) "Durduruldu. Devam etmek için oluşturmayı yeniden başlatın."
                        else
                            (if (current?.enFinal == true)
                                "İngilizce hazır. Türkçe işlemi tamamlanamadı. "
                            else "AI işlemi tamamlanamadı. ") +
                                (e.cause?.message ?: e.message ?: e.javaClass.simpleName)
                    } catch (e: LinkageError) {
                        "Whisper yüklenemedi. ${e.message}"
                    }
                change {
                    it.copy(
                        done = true,
                        message = message,
                        percent = if (message.startsWith("Hazır")) 100 else it.percent,
                    )
                }
                AiWorkService.complete(message)
            }
        } catch (e: Exception) {
            current = null
            throw e
        }
    }
}
