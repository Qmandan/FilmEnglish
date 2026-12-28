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
    val rhythm = Rhythm()
    var voiced = 0
    private var quiet = 0
    private var noise = 70

    fun accept(samples: ShortArray, n: Int): Boolean {
        val level = (0 until n).sumOf { abs(samples[it].toInt()) } / n
        val active = level > maxOf(130, noise * 3)
        rhythm.add(n, active)
        if (active) {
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
    private val mode: Lesson = Lesson.NORMAL,
    private val roles: Set<Int> = emptySet(),
    private val onClose: () -> Unit,
) {
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val model = ModelDownloader.modelFile(a)
    private val originalVolume = a.player.volume
    private val folder = PracticeTools.folder(a.uri.toString())
    private var round = 0
    private var replayData: ShortArray? = null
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
    private val dubbed = a.button("Kendi sesimle izle") { playDub() }
    private val halt =
        a.button("Duraklat") {
            reset()
            status.text = "Duraklatıldı · Devam etmek için tekrar başlat"
        }
    private val dialog = AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK).create()

    private fun refresh() {
        phrase.text =
            when {
                mode == Lesson.FADE && !revealed -> PracticeTools.prompt(cue.text, round)
                hide.isChecked && !revealed -> "Metin gizli"
                else -> cue.text
            }
        own.isEnabled = pcm != null
        pair.isEnabled = pcm != null
        dubbed.isEnabled = replayData != null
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
            addView(
                row(
                    halt,
                    a.button("Baştan") {
                        round = 0
                        attempts = 0
                        begin()
                    },
                )
            )
            addView(stop, LinearLayout.LayoutParams(-1, a.dp(48)))
            if (mode == Lesson.DUB) addView(dubbed)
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
            if (mode != Lesson.FADE) addView(hide)
            if (mode !in listOf(Lesson.ROLE, Lesson.FLOW, Lesson.DUB)) {
                addView(advance)
                addView(retry)
            }
            addView(
                a.text(
                    "Kelime eşleşmesi ölçülür. Kayıt yalnızca bu çalışma sırasında bellekte tutulur.",
                    12f,
                )
            )
        }
        dialog.setTitle(mode.title)
        val scroll = a.scrollContent(box)
        dialog.setView(scroll)
        status.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) {
                    scroll.scrollTo(0, 0)
                }

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            }
        )
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Kapat") { _, _ -> }
        dialog.setOnDismissListener { release() }
        dialog.show()
        dialog.window?.apply {
            setGravity(android.view.Gravity.BOTTOM)
            setDimAmount(0f)
        }
        begin()
    }

    private fun compact(on: Boolean) {
        val h = a.resources.displayMetrics.heightPixels
        val height =
            if (on) minOf(a.dp(250), (h * .60f).toInt())
            else minOf(h, maxOf(a.dp(320), (h * .66f).toInt()))
        dialog.window?.setLayout(-1, height)
        if (on) a.showControls(false)
    }

    private fun begin() {
        when {
            mode != Lesson.ROLE -> original(1f, 1)
            index !in roles -> original(1f, 3)
            else -> {
                reset()
                report.text = ""
                revealed = false
                refresh()
                a.player.seekTo((cue.start + a.offsets[0]).coerceAtLeast(0))
                status.text = "Senin sıran · Hazırlan"
                val id = epoch
                ui.postDelayed({ record(id, 1f) }, 850)
            }
        }
    }

    private fun reset() {
        epoch++
        ui.removeCallbacksAndMessages(null)
        stop.visibility = View.GONE
        a.player.pause()
        a.player.volume = originalVolume
        if (!closed) compact(false)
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
        replayData = null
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
        replayData = null
        round = 0
        report.text = ""
        begin()
    }

    private fun original(rate: Float, after: Int) {
        if (closed) return
        reset()
        compact(true)
        if (after == 1) {
            replayData = null
            report.text = ""
            pcm = null
        }
        revealed = false
        refresh()
        val id = epoch
        val start = (cue.start + a.offsets[0] - 120).coerceAtLeast(0L)
        val end = (cue.end + a.offsets[0]).coerceAtLeast(start + 100L)
        status.text =
            when {
                mode == Lesson.FADE -> "Tur ${round+1} / 4 · Dinle"
                mode == Lesson.ROLE && after == 3 -> "Diğer karakter · ${index+1} / ${cues.size}"
                else -> "${index+1} / ${cues.size} · Dinle"
            }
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
                        3 -> ui.postDelayed({ next() }, 220)
                        2 -> ui.postDelayed({ listenBack() }, 280)
                        else -> {
                            compact(false)
                            status.text = "Dinleme tamamlandı"
                        }
                    }
                }
            },
            55,
        )
    }

    private fun playDub() {
        val data = replayData ?: return
        reset()
        compact(true)
        revealed = false
        refresh()
        status.text = "Dublajın oynatılıyor"
        val id = epoch
        a.player.volume = 0f
        a.player.setPlaybackSpeed(1f)
        a.player.seekTo((cue.start + a.offsets[0]).coerceAtLeast(0L))
        a.player.play()
        val deadline = SystemClock.elapsedRealtime() + 30000
        var playing = false
        ui.post(
            object : Runnable {
                override fun run() {
                    if (id != epoch || closed) return
                    if (
                        a.player.playerError != null ||
                            a.player.playbackState == Player.STATE_ENDED ||
                            SystemClock.elapsedRealtime() > deadline
                    ) {
                        reset()
                        status.text = "Dublaj bitti"
                        return
                    }
                    if (!playing && a.player.isPlaying) {
                        playing = true
                        playSamples(data, true)
                        if (id != epoch) return
                    }
                    if (playing && a.player.currentPosition >= cue.end + a.offsets[0])
                        a.player.pause()
                    ui.postDelayed(this, 35)
                }
            }
        )
    }

    private fun listenBack() {
        val data = pcm ?: return
        reset()
        playSamples(data, false)
    }

    private fun playSamples(data: ShortArray, dub: Boolean) {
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
            status.text = if (dub) "Kendi sesinle sahne" else "Kendi kaydın"
            out.play()
            ui.postDelayed(
                {
                    reset()
                    status.text = "Dinleme tamamlandı"
                },
                if (dub) maxOf(cue.end - cue.start, data.size / 16L) + 100
                else data.size / 16L + 150,
            )
        } catch (_: Exception) {
            reset()
            status.text = "Kayıt oynatılamadı."
        }
    }

    private fun record(id: Int, rate: Float) {
        if (id != epoch || closed || !a.foreground) return
        compact(false)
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
                        if (mode == Lesson.DUB) {
                            compact(true)
                            a.player.volume = 0f
                            a.player.setPlaybackSpeed(rate)
                            a.player.seekTo((cue.start + a.offsets[0]).coerceAtLeast(0))
                            a.player.play()
                            ui.post(
                                object : Runnable {
                                    override fun run() {
                                        if (!active() || stop.visibility != View.VISIBLE) return
                                        if (a.player.currentPosition >= cue.end + a.offsets[0])
                                            a.player.pause()
                                        else ui.postDelayed(this, 35)
                                    }
                                }
                            )
                        }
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
                    if (mode == Lesson.DUB) {
                        a.player.pause()
                        a.player.volume = originalVolume
                        a.player.setPlaybackSpeed(before)
                        compact(false)
                        replayData =
                            data.copyOfRange(maxOf(0, gate.rhythm.first - 800), gate.rhythm.end)
                    }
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
                post { evaluate(heard, rate, gate.rhythm) }
            } catch (e: Throwable) {
                post {
                    reset()
                    status.text = e.message ?: "Ses değerlendirilemedi."
                }
            }
        }
    }

    private fun evaluate(heard: String, rate: Float, rhythm: Rhythm) {
        val score = StudyTools.score(cue.text, heard)
        val ok =
            SpokenWords.passed(
                score.percent,
                goal,
                score.missing.isNotEmpty() || score.extra.isNotEmpty(),
            )
        PracticeTools.mark(a.prefs, folder, cue, ok)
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
        report.append(
            rhythm.summary(StudyTools.token.findAll(heard).count(), cue.end - cue.start) + "\n"
        )
        if (!ok) report.append("Zorlandığım cümlelere eklendi\n")
        if (mode == Lesson.DUB) {
            ui.postDelayed({ playDub() }, 2200)
            return
        }
        val action =
            PracticeTools.nextAction(
                mode,
                ok,
                round,
                attempts,
                advance.isChecked,
                retry.isChecked,
                index < cues.lastIndex,
            )
        if (action == "end") {
            report.append("Çalışma tamamlandı")
            return
        }
        if (action == "stop") {
            return
        }
        report.append(if (action == "next") "Sonraki repliğe geçilecek" else "Tekrar başlayacak")
        ui.postDelayed(
            {
                when (action) {
                    "fade" -> {
                        round++
                        original(rate, 1)
                    }
                    "next" ->
                        if (advance.isChecked || mode == Lesson.ROLE || mode == Lesson.FLOW) next()
                    "retry" ->
                        if (retry.isChecked) {
                            attempts++
                            original(rate, 1)
                        }
                }
            },
            if (mode == Lesson.FLOW || mode == Lesson.ROLE) 2000L else 4000L,
        )
    }
}
