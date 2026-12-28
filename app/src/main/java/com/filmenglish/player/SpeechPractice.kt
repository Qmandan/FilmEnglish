package com.filmenglish.player

import android.app.AlertDialog
import android.media.*
import android.os.*
import android.view.View
import android.widget.*
import androidx.media3.common.Player
import com.filmenglish.player.MainActivity.Cue
import java.util.concurrent.Executors
import kotlin.math.abs

internal class VoiceGate {
    var voiced = 0
    private var quiet = 0
    private var noise = 70

    fun accept(samples: ShortArray, n: Int): Boolean {
        val level = (0 until n).sumOf { abs(samples[it].toInt()) } / n
        if (level > maxOf(130, noise * 3)) {
            voiced += n
            quiet = 0
        } else {
            if (voiced == 0) noise = (noise * 15 + level) / 16
            quiet += n
        }
        return voiced >= 1920 && quiet >= 16000
    }
}

internal object SpokenWords {
    fun parse(raw: String) =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.matches(Regex("""\d+ --> \d+ ms""")) }
            .joinToString(" ")
            .replace(Regex("""\[[^]]*]|\([^)]*\)"""), " ")
            .trim()

    fun passed(percent: Int, target: Int, errors: Boolean) =
        percent >= target && (target != 100 || !errors)
}

@androidx.media3.common.util.UnstableApi
internal class SpeechPractice(
    private val a: MainActivity,
    private val cues: List<Cue>,
    private var index: Int,
    private val onClose: () -> Unit,
) {
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val model = ModelDownloader.modelFile(a)
    private val before = a.player.playbackParameters.speed
    private var handle = 0L
    @Volatile private var epoch = 0
    @Volatile private var closed = false
    @Volatile private var finishMic = false
    private var track: AudioTrack? = null
    private var pcm: ShortArray? = null
    private val cue
        get() = cues[index]

    private val status = a.text("", 17f).apply { setTextColor(0xff89e6c0.toInt()) }
    private val phrase = a.text("", 19f)
    private val report = a.text("", 16f)
    private val targets = listOf(70, 80, 90, 100)
    private var goal = a.prefs.getInt("voiceGoal", 80)

    private fun option(label: String, key: String) =
        CheckBox(a).apply {
            text = label
            isChecked = a.prefs.getBoolean(key, false)
            setOnCheckedChangeListener { _, value -> a.prefs.edit().putBoolean(key, value).apply() }
        }

    private val hide = option("Dinlerken ve konuşurken metni gizle", "voiceHide")
    private val advance = option("Hedefe ulaşınca sonraki cümle", "voiceNext")
    private val retry = option("Hedefin altında otomatik tekrar", "voiceRetry")
    private var revealed = false
    private var attempts = 0
    private val stop: Button =
        a.button("Kaydı bitir") {
            finishMic = true
            stopButtonOff()
        }

    private fun stopButtonOff() {
        stop.isEnabled = false
    }

    private val own = a.button("Sesimi dinle") { listenBack() }
    private val pair = a.button("Art arda dinle") { original(1f, 2) }
    private val dialog = AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK).create()

    private fun refresh() {
        phrase.text = if (hide.isChecked && !revealed) "Metin gizli" else cue.text
        own.isEnabled = pcm != null
        pair.isEnabled = pcm != null
    }

    private fun row(vararg buttons: Button) =
        a.row().apply {
            buttons.forEach {
                addView(
                    it,
                    LinearLayout.LayoutParams(0, a.dp(48), 1f).apply { setMargins(3, 4, 3, 4) },
                )
            }
        }

    fun show() {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val threshold = a.button("Hedef %$goal") {}
        threshold.setOnClickListener {
            goal = targets[(targets.indexOf(goal) + 1) % targets.size]
            threshold.text = "Hedef %$goal"
            a.prefs.edit().putInt("voiceGoal", goal).apply()
        }
        hide.setOnClickListener { refresh() }
        with(box) {
            addView(status)
            addView(phrase)
            addView(report)
            addView(stop, LinearLayout.LayoutParams(-1, a.dp(48)))
            addView(
                row(
                    a.button("Dinle ve konuş") {
                        attempts = 0
                        original(1f, 1)
                    },
                    a.button("Yavaş çalış") {
                        attempts = 0
                        original(.75f, 1)
                    },
                )
            )
            addView(row(a.button("Orijinal") { original(1f, 0) }, own, pair))
            addView(row(threshold, a.button("Sonraki") { next() }))
            addView(hide)
            addView(advance)
            addView(retry)
            addView(
                a.text(
                    "Kelime eşleşmesi ölçülür. Kayıt yalnızca bu çalışma sırasında bellekte tutulur.",
                    12f,
                )
            )
        }
        dialog.setTitle("Shadowing · Konuş ve değerlendir")
        dialog.setView(a.scrollContent(box))
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Kapat") { _, _ -> }
        dialog.setOnDismissListener { release() }
        dialog.show()
        original(1f, 1)
    }

    private fun reset() {
        epoch++
        ui.removeCallbacksAndMessages(null)
        stop.visibility = View.GONE
        a.player.pause()
        a.player.setPlaybackSpeed(before)
        track?.let {
            runCatching { it.stop() }
            it.release()
        }
        track = null
    }

    fun close() {
        dialog.dismiss()
        release()
    }

    private fun release() {
        if (closed) return
        closed = true
        reset()
        pcm = null
        worker.execute { if (handle != 0L) WhisperBridge.nativeClose(handle) }
        worker.shutdown()
        onClose()
    }

    private fun next() {
        if (index >= cues.lastIndex) {
            reset()
            status.text = "Son cümleye ulaştın."
            return
        }
        index++
        attempts = 0
        pcm = null
        original(1f, 1)
    }

    private fun original(rate: Float, after: Int) {
        if (closed) return
        reset()
        if (after == 1) {
            report.text = ""
            pcm = null
        }
        revealed = false
        refresh()
        val id = epoch
        val start = (cue.start + a.offsets[0] - 120).coerceAtLeast(0L)
        val end = (cue.end + a.offsets[0]).coerceAtLeast(start + 100L)
        status.text = "${index+1} / ${cues.size} · Dinle"
        val started = SystemClock.elapsedRealtime()
        a.player.setPlaybackSpeed(rate)
        a.player.seekTo(start)
        a.player.play()
        ui.postDelayed(
            object : Runnable {
                override fun run() {
                    if (id != epoch || closed) return
                    if (
                        a.player.playerError != null ||
                            SystemClock.elapsedRealtime() - started > 30000 + (end - start) * 2
                    ) {
                        reset()
                        status.text = "Sahne oynatılamadı."
                        return
                    }
                    if (
                        a.player.currentPosition < end &&
                            a.player.playbackState != Player.STATE_ENDED
                    ) {
                        ui.postDelayed(this, 35)
                        return
                    }
                    a.player.pause()
                    a.player.setPlaybackSpeed(before)
                    when (after) {
                        1 -> ui.postDelayed({ record(id, rate) }, 250)
                        2 -> ui.postDelayed({ listenBack() }, 280)
                        else -> status.text = "Dinleme tamamlandı"
                    }
                }
            },
            55,
        )
    }

    private fun listenBack() {
        val data = pcm ?: return
        reset()
        try {
            val out =
                AudioTrack.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(16000)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(data.size * 2)
                    .build()
            track = out
            check(out.write(data, 0, data.size) == data.size)
            status.text = "Kendi kaydın"
            out.play()
            ui.postDelayed(
                {
                    reset()
                    status.text = "Dinleme tamamlandı"
                },
                data.size / 16L + 150,
            )
        } catch (_: Exception) {
            reset()
            status.text = "Kayıt oynatılamadı."
        }
    }

    private fun record(id: Int, rate: Float) {
        if (id != epoch || closed || !a.foreground) return
        status.text = "Mikrofon hazırlanıyor…"
        finishMic = false
        fun active() = !closed && epoch == id
        fun post(action: () -> Unit) {
            ui.post { if (active()) action() }
        }
        worker.execute {
            if (!active()) return@execute
            try {
                check(
                    a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    "Mikrofon izni gerekli."
                }
                val min =
                    AudioRecord.getMinBufferSize(
                        16000,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                check(min > 0) { "16 kHz mikrofon kullanılamıyor." }
                val samples = ShortArray(16000 * 25)
                val frame = ShortArray(320)
                val gate = VoiceGate()
                var used = 0
                val mic =
                    AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        16000,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        maxOf(min, 8192),
                    )
                try {
                    mic.startRecording()
                    check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        "Mikrofon açılamadı."
                    }
                    post {
                        status.text = "● Şimdi konuş · En fazla 25 sn"
                        stop.visibility = View.VISIBLE
                        stop.isEnabled = true
                    }
                    val until = SystemClock.elapsedRealtime() + 26000
                    while (
                        active() &&
                            !finishMic &&
                            used + frame.size <= samples.size &&
                            SystemClock.elapsedRealtime() < until
                    ) {
                        val n = mic.read(frame, 0, frame.size, AudioRecord.READ_NON_BLOCKING)
                        check(n >= 0) { "Mikrofon kesildi." }
                        if (n == 0) {
                            Thread.sleep(10)
                            continue
                        }
                        frame.copyInto(samples, used, 0, n)
                        used += n
                        if (gate.accept(frame, n) || used >= 96000 && gate.voiced < 1920) break
                    }
                } finally {
                    runCatching { mic.stop() }
                    mic.release()
                }
                if (!active()) return@execute
                check(gate.voiced >= 1920) { "Ses algılanmadı. Tekrar dene." }
                val data = samples.copyOf(used)
                post {
                    pcm = data
                    refresh()
                    stop.visibility = View.GONE
                    status.text = "Cihazda değerlendiriliyor…"
                }
                if (handle == 0L) {
                    ModelDownloader.verify(a.applicationContext, model) { !active() }
                    if (!active()) return@execute
                    handle = WhisperBridge.nativeOpen(model.absolutePath)
                }
                check(handle != 0L) { "Model açılamadı." }
                val input = if (used < 32000) data.copyOf(32000) else data
                val raw =
                    WhisperBridge.nativeFast(handle, input, AiProtection.workers(a))
                        .toString(Charsets.UTF_8)
                val heard = SpokenWords.parse(raw)
                check(StudyTools.token.containsMatchIn(heard)) {
                    "Konuşma çözülemedi. Yeniden dene."
                }
                post { evaluate(heard, rate) }
            } catch (e: Throwable) {
                post {
                    stop.visibility = View.GONE
                    status.text = e.message ?: "Ses değerlendirilemedi."
                }
            }
        }
    }

    private fun evaluate(heard: String, rate: Float) {
        val score = StudyTools.score(cue.text, heard)
        val ok =
            SpokenWords.passed(
                score.percent,
                goal,
                score.missing.isNotEmpty() || score.extra.isNotEmpty(),
            )
        revealed = true
        refresh()
        status.text =
            "Kelime eşleşmesi %${score.percent} · " + if (ok) "Hedefe ulaştın" else "Hedef %$goal"
        report.text = buildString {
            append("Algılanan · $heard\n")
            if (score.missing.isNotEmpty())
                append("Eksik veya farklı · " + score.missing.joinToString(", ") + "\n")
            if (score.extra.isNotEmpty())
                append("Fazladan veya farklı · " + score.extra.joinToString(", ") + "\n")
        }
        if (ok && advance.isChecked && index < cues.lastIndex) {
            report.append("4 sn sonra sonraki cümle")
            ui.postDelayed({ if (advance.isChecked) next() }, 4000)
        } else if (!ok && retry.isChecked && attempts < 3) {
            report.append("4 sn sonra tekrar")
            ui.postDelayed(
                {
                    if (retry.isChecked) {
                        attempts++
                        original(rate, 1)
                    }
                },
                4000,
            )
        }
    }
}
