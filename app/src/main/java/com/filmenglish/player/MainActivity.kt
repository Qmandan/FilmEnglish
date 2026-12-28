package com.filmenglish.player

import android.app.*
import android.content.*
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.*
import android.view.*
import android.widget.*
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.concurrent.thread

@UnstableApi
class MainActivity : Activity() {
    data class Cue(val start: Long, val end: Long, val text: String)

    data class Track(val label: String, val cues: List<Cue>)

    lateinit var player: ExoPlayer
    lateinit var view: PlayerView
    lateinit var root: FrameLayout
    lateinit var panel: LinearLayout
    lateinit var overlay: ScrollView
    var full = false
    lateinit var last: TextView
    lateinit var status: TextView
    lateinit var captions: Array<TextView>
    lateinit var choices: Array<Spinner>
    lateinit var audio: Spinner
    lateinit var play: Button
    lateinit var seek: SeekBar
    var tracks = listOf<Track>()
    var selected = intArrayOf(-1, -1)
    var pos = floatArrayOf(.75f, .9f)
    var back = 5
    var forward = 10
    var loop = false
    var loopCue: Cue? = null
    var lastCue: Cue? = null
    var lastTexts = arrayOf("", "")
    var generation = 0
    var dragging = false
    var uri: Uri? = null
    var audioOptions = listOf<Pair<Tracks.Group, Int>>()
    var updatingAudio = false
    lateinit var backButton: Button
    lateinit var forwardButton: Button
    lateinit var quick: LinearLayout
    lateinit var more: LinearLayout
    var expanded = true
    var audioSignature = ""
    lateinit var topBar: LinearLayout
    lateinit var centerBar: LinearLayout
    lateinit var clock: TextView
    lateinit var fileTitle: TextView
    var locked = false
    var sizes = floatArrayOf(20f, 20f)
    var offsets = longArrayOf(0, 0)
    var touchingControls = false
    var hideArmed = false
    val hideTask = Runnable {
        hideArmed = false
        if (canAutoHide()) showControls(false)
    }
    lateinit var loopButton: Button
    lateinit var loopIndicator: TextView
    lateinit var welcome: LinearLayout
    var gestureY = 0f
    var gestureX = 0f
    var gestureMode = 0
    var gestureBase = 0f
    var lastSave = 0L

    fun filmKey(suffix: String) = uri?.toString()?.let { "$it::$suffix" }

    fun saveFilm() {
        val u = uri ?: return
        if (player.playbackState == Player.STATE_IDLE) return
        prefs.edit().putLong(u.toString(), player.currentPosition).apply()
    }

    fun saveCaptionSettings() {
        prefs
            .edit()
            .putFloat("size0", sizes[0])
            .putFloat("size1", sizes[1])
            .putLong("offset0", offsets[0])
            .putLong("offset1", offsets[1])
            .apply()
    }

    val handler = Handler(Looper.getMainLooper())
    val prefs by lazy { getSharedPreferences("settings", 0) }

    fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    fun text(s: String, size: Float = 14f) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(Color.WHITE)
        }

    fun button(s: String, f: () -> Unit) =
        Button(this).apply {
            text = s
            isAllCaps = false
            setTextColor(0xffb8f4dd.toInt())
            background =
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xe6223035.toInt())
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(1), 0xff40534f.toInt())
                }
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            textSize = 13f
            setOnClickListener { f() }
        }

    fun row() =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

    fun LinearLayout.addButton(s: String, f: () -> Unit) {
        addView(button(s, f), LinearLayout.LayoutParams(0, dp(42), 1f))
    }

    fun spinner() =
        Spinner(this, Spinner.MODE_DIALOG).apply { setBackgroundColor(0xff25343c.toInt()) }

    fun options(s: Spinner, labels: List<String>, callback: (Int) -> Unit) {
        s.onItemSelectedListener = null
        s.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        s.onItemSelectedListener =
            object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(p: AdapterView<*>?) {}

                override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) {
                    callback(i)
                }
            }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        back = prefs.getInt("back", 5)
        forward = prefs.getInt("forward", 10)
        pos = floatArrayOf(prefs.getFloat("p0", .75f), prefs.getFloat("p1", .9f))
        sizes = floatArrayOf(prefs.getFloat("size0", 20f), prefs.getFloat("size1", 20f))
        offsets = longArrayOf(prefs.getLong("offset0", 0), prefs.getLong("offset1", 0))
        player = ExoPlayer.Builder(this).build()
        smartMode = prefs.getInt("smartMode", 0)
        root = FrameLayout(this).apply { setBackgroundColor(0xff091114.toInt()) }
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val bars =
                    insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                    )
                v.setPadding(
                    if (full) 0 else bars.left,
                    if (full) 0 else bars.top,
                    if (full) 0 else bars.right,
                    if (full) 0 else bars.bottom,
                )
            } else {
                v.setPadding(
                    if (full) 0 else insets.systemWindowInsetLeft,
                    if (full) 0 else insets.systemWindowInsetTop,
                    if (full) 0 else insets.systemWindowInsetRight,
                    if (full) 0 else insets.systemWindowInsetBottom,
                )
            }
            insets
        }
        view =
            PlayerView(this).apply {
                player = this@MainActivity.player
                useController = false
                subtitleView?.visibility = View.GONE
                resizeMode = prefs.getInt("resizeMode", AspectRatioFrameLayout.RESIZE_MODE_FIT)
            }
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        val detector =
            GestureDetector(
                this,
                object : GestureDetector.SimpleOnGestureListener() {
                    override fun onDown(e: MotionEvent) = true

                    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                        if (!locked)
                            showControls(
                                if (portraitMode()) true
                                else !player.isPlaying || overlay.visibility != View.VISIBLE
                            )
                        if (full) immersive()
                        return true
                    }

                    override fun onDoubleTap(e: MotionEvent): Boolean {
                        if (!locked) jump(if (e.x < root.width / 2) -back else forward)
                        return true
                    }
                },
            )
        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gestureX = e.x
                    gestureY = e.y
                    gestureMode = 0
                    gestureBase =
                        if (e.x < view.width / 2) {
                            window.attributes.screenBrightness.takeIf { it >= 0f } ?: .5f
                        } else player.volume
                    detector.onTouchEvent(e)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = gestureY - e.y
                    if (
                        full &&
                            !locked &&
                            (gestureMode != 0 ||
                                kotlin.math.abs(dy) > dp(18) &&
                                    kotlin.math.abs(dy) > kotlin.math.abs(e.x - gestureX) * 1.4f)
                    ) {
                        if (gestureMode == 0) {
                            gestureMode = if (gestureX < view.width / 2) 1 else 2
                            val cancel = MotionEvent.obtain(e)
                            cancel.action = MotionEvent.ACTION_CANCEL
                            detector.onTouchEvent(cancel)
                            cancel.recycle()
                        }
                        val delta = dy / view.height.coerceAtLeast(1)
                        if (gestureMode == 1) {
                            window.attributes =
                                window.attributes.apply {
                                    screenBrightness = (gestureBase + delta).coerceIn(.02f, 1f)
                                }
                        } else {
                            player.volume = (gestureBase + delta).coerceIn(0f, 1f)
                        }
                        true
                    } else detector.onTouchEvent(e)
                }
                else ->
                    if (gestureMode != 0) {
                        gestureMode = 0
                        true
                    } else detector.onTouchEvent(e)
            }
            true
        }
        captions =
            Array(2) { i ->
                text("", sizes[i]).apply caption@{
                    gravity = Gravity.CENTER
                    setTextColor(if (i == 0) Color.WHITE else 0xffffdf75.toInt())
                    setShadowLayer(5f, 1f, 1f, Color.BLACK)
                    setPadding(dp(12), dp(3), dp(12), dp(3))
                    root.addView(this, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
                    val gestures =
                        GestureDetector(
                            this@MainActivity,
                            object : GestureDetector.SimpleOnGestureListener() {
                                override fun onDown(e: MotionEvent) = true

                                override fun onSingleTapUp(e: MotionEvent): Boolean {
                                    if (!locked) subtitleWord(this@caption, i, e, false)
                                    return true
                                }

                                override fun onLongPress(e: MotionEvent) {
                                    if (!locked) subtitleWord(this@caption, i, e, true)
                                }
                            },
                        )
                    setOnTouchListener { _, e ->
                        gestures.onTouchEvent(e)
                        true
                    }
                }
            }
        applyAppearance()
        panel =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), dp(5), dp(8), dp(5))
                setBackgroundColor(0xcc0c171b.toInt())
            }
        overlay =
            ScrollView(this).apply {
                addView(panel)
                isFillViewport = false
            }
        root.addView(overlay, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            place()
            layoutVideo()
        }
        quick = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        more = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(quick)
        panel.addView(more)
        captionColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        captionWindow =
            ScrollView(this).apply {
                addView(captionColumn)
                visibility = View.GONE
                isVerticalScrollBarEnabled = true
                setOnTouchListener { _, e ->
                    if (e.actionMasked == MotionEvent.ACTION_DOWN && !locked) showControls(true)
                    false
                }
            }
        root.addView(captionWindow, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        captionColumn.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (portraitMode()) relayout()
        }
        topBar =
            row().apply {
                setPadding(dp(6), 0, dp(6), 0)
                setBackgroundColor(0xe510191d.toInt())
            }
        root.addView(topBar, FrameLayout.LayoutParams(-1, dp(48), Gravity.TOP))
        fun header(s: String, desc: String, f: () -> Unit) {
            val key =
                button(s, f).apply {
                    textSize = if (s.length == 1) 22f else 13f
                    background = surface(Color.TRANSPARENT, 12)
                    contentDescription = desc
                }
            topBar.addView(key, LinearLayout.LayoutParams(dp(44), dp(46)))
        }
        header("‹", "Geri veya film seç") { if (full) toggleFull() else pickFilm() }
        fileTitle =
            text("Film English", 15f).apply {
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            }
        topBar.addView(fileTitle, LinearLayout.LayoutParams(0, -1, 1f))
        header("♫", "Film dili") { audioDialog() }
        header("EN", "Birinci altyazı") { subtitleDialog(0) }
        header("TR", "İkinci altyazı") { subtitleDialog(1) }
        header("⋮", "Menü") { advancedMenu() }
        centerBar = row().apply { gravity = Gravity.CENTER }
        root.addView(centerBar, FrameLayout.LayoutParams(dp(220), dp(54), Gravity.CENTER))
        backButton = button("−$back sn") { jump(-back) }
        play =
            button("▶") {
                    when {
                        player.playbackState == Player.STATE_ENDED -> {
                            player.seekTo(0)
                            player.play()
                        }
                        player.playWhenReady -> player.pause()
                        else -> player.play()
                    }
                    showControls(true)
                }
                .apply {
                    textSize = 20f
                    contentDescription = "Oynat"
                    background = surface(0xff356355.toInt(), 28)
                }
        forwardButton = button("+$forward sn") { jump(forward) }
        listOf(backButton, play, forwardButton).forEach { key ->
            val size = if (key === play) dp(52) else dp(48)
            if (key !== play) {
                key.textSize = 12f
                key.background = surface(0xe8233a37.toInt(), 24)
            }
            centerBar.addView(
                key,
                LinearLayout.LayoutParams(if (key === play) size else dp(62), size).apply {
                    leftMargin = dp(6)
                    rightMargin = dp(6)
                },
            )
        }
        root.setOnClickListener { if (!locked && uri != null) showControls(true) }
        loopIndicator =
            text("", 12f).apply {
                gravity = Gravity.CENTER
                setTextColor(0xff94edd2.toInt())
                visibility = View.GONE
                setShadowLayer(5f, 0f, 1f, Color.BLACK)
                setOnClickListener { if (!locked) repeatMenu() }
            }
        root.addView(loopIndicator, FrameLayout.LayoutParams(-1, dp(24), Gravity.TOP))

        status = text("Film seç", 12f)
        more.addView(status)
        clock = text("00:00 / 00:00", 12f)
        quick.addView(clock)
        seek = SeekBar(this)
        seek.max = 1000
        quick.addView(seek, LinearLayout.LayoutParams(-1, dp(28)))
        seek.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(s: SeekBar) {
                    dragging = true
                    cancelHide()
                }

                override fun onStopTrackingTouch(s: SeekBar) {
                    if (player.duration > 0) player.seekTo(player.duration * s.progress / 1000)
                    dragging = false
                    armHide()
                }

                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {}
            }
        )
        clock.gravity = Gravity.CENTER_HORIZONTAL
        clock.setTextColor(0xffafc6c3.toInt())
        seek.progressTintList = android.content.res.ColorStateList.valueOf(0xff94e4c4.toInt())
        seek.thumbTintList = seek.progressTintList
        val controls = row()
        fun key(label: String, action: () -> Unit): Button {
            val b =
                button(label, action).apply {
                    textSize = 12f
                    setPadding(0, 0, 0, 0)
                    background = surface(0xff1a292c.toInt(), 14)
                }
            controls.addView(
                b,
                LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    leftMargin = dp(2)
                    rightMargin = dp(2)
                },
            )
            return b
        }
        key("Kilit") {
            locked = true
            showControls(false)
            Toast.makeText(this, "Kilidi açmak için geri tuşuna basın", Toast.LENGTH_SHORT).show()
        }
        speedKey = key("1.0×") { speedDialog() }
        key("Önceki") { navigate(-1) }
        loopButton =
            key("Döngü\nKapalı") {
                if (abStart != null && abEnd == null) abDialog() else toggleSentence()
            }
        loopButton.setOnLongClickListener {
            repeatMenu()
            true
        }
        key("Sonraki") { navigate(1) }
        key("Tam\nekran") { toggleFull() }
        quick.addView(controls)
        studyRow = row()
        fun action(label: String, run: () -> Unit) {
            studyRow.addView(
                button(label, run).apply {
                    setTextColor(0xffa5ebcd.toInt())
                    background = surface(0xff1b3933.toInt(), 14)
                },
                LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                    leftMargin = dp(3)
                    rightMargin = dp(3)
                    topMargin = dp(8)
                },
            )
        }
        action("Tekrar") { replayLast() }
        action("Öğren") { learningDialog() }
        action("AI Altyazı") { aiManager() }
        quick.addView(studyRow)

        jobLine =
            text("", 12f).apply {
                visibility = View.GONE
                gravity = Gravity.CENTER
                setTextColor(0xff91e5c7.toInt())
                setOnClickListener { progressDialog() }
            }
        quick.addView(jobLine)
        learningStatus =
            text("", 14f).apply {
                setTextColor(0xffa5ebcd.toInt())
                gravity = Gravity.CENTER
                visibility = View.GONE
            }
        quick.addView(learningStatus, 0)
        last = text("Son cümle", 15f)
        more.addView(last)
        audio = spinner()
        choices = Array(2) { spinner() }
        more.visibility = View.GONE
        expanded = false
        val open = row()
        open.addButton("Film seç") { pickFilm() }
        open.addButton("Ayarlar") { settingsDialog() }
        more.addView(open)
        player.addListener(
            object : Player.Listener {
                override fun onTracksChanged(t: Tracks) {
                    updateAudio(t)
                }

                override fun onIsPlayingChanged(p: Boolean) {
                    AiProtection.watching = p
                    play.text = if (p) "Ⅱ" else "▶"
                    play.contentDescription = if (p) "Duraklat" else "Oynat"
                    if (p) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        armHide()
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        cancelHide()
                        if (
                            (!player.playWhenReady || player.playbackState == Player.STATE_ENDED) &&
                                uri != null &&
                                !locked
                        )
                            showControls(true)
                    }
                }

                override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
                    if (!ready && uri != null && !locked) showControls(true)
                }

                override fun onPlayerError(e: PlaybackException) {
                    status.text = "Oynatma hatası: ${e.errorCodeName}"
                    Toast.makeText(this@MainActivity, status.text, Toast.LENGTH_LONG).show()
                    showControls(true)
                }
            }
        )
        buildWelcome()
        showControls(false)
        immersive()
        handler.post(tick)
    }

    fun buildWelcome() {
        welcome =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(28), dp(24), dp(28), dp(24))
                setBackgroundColor(0xff10191c.toInt())
            }
        val logo =
            ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(packageName))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        welcome.addView(logo, LinearLayout.LayoutParams(dp(96), dp(96)))
        fun line(value: String, size: Float, color: Int) {
            welcome.addView(
                text(value, size).apply {
                    gravity = Gravity.CENTER
                    setTextColor(color)
                    setPadding(0, dp(8), 0, dp(8))
                },
                LinearLayout.LayoutParams(-1, -2),
            )
        }
        line("Film English", 30f, Color.WHITE)
        line("Watch. Listen. Learn.", 17f, 0xffa5ebcd.toInt())
        line("Film izle, dinle, İngilizceni geliştir.", 14f, Color.LTGRAY)
        welcome.addView(
            button("Film seç") { pickFilm() },
            LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(24) },
        )
        welcome.addView(
            button("Kaldığın yerden devam et") {
                val saved = prefs.getString("recent_uri", null)
                if (saved == null) {
                    pickFilm()
                } else {
                    onActivityResult(7, RESULT_OK, Intent().setData(Uri.parse(saved)))
                }
            },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) },
        )
        line("Film English 5.3", 12f, Color.LTGRAY)
        root.addView(welcome, FrameLayout.LayoutParams(-1, -1))
    }

    fun pickFilm() {
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "video/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            7,
        )
    }

    private var wordDialog: AlertDialog? = null
    private var wordTranslator: com.google.mlkit.nl.translate.Translator? = null
    private var wordRequest = 0
    private var speech: android.speech.tts.TextToSpeech? = null
    private var speechReady = false
    private var smartMode = 0
    private var dictation: AlertDialog? = null

    private fun smartDialog() {
        val options =
            arrayOf(
                "Çift altyazı",
                "Türkçeyi 1,5 sn sonra göster",
                "Türkçeyi yalnız duraklatınca göster",
            )
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Akıllı altyazı")
            .setSingleChoiceItems(options, smartMode) { dialog, n ->
                smartMode = n
                prefs.edit().putInt("smartMode", n).apply()
                dialog.dismiss()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun speakEnglish(phrase: String, rate: Float) {
        val engine = speech
        if (phrase.isBlank() || !speechReady || engine == null) {
            Toast.makeText(this, "Çeviri veya ses motoru hazırlanıyor", Toast.LENGTH_SHORT).show()
            return
        }
        val voice =
            engine.voices
                .orEmpty()
                .filter {
                    it.locale.language == "en" &&
                        !it.isNetworkConnectionRequired &&
                        android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in
                            it.features.orEmpty()
                }
                .maxByOrNull { it.quality + if (it.locale.country == "US") 1000 else 0 }
        if (voice == null || engine.setVoice(voice) < 0) {
            Toast.makeText(
                    this,
                    "Android ses ayarlarından çevrimdışı İngilizce ses indirin.",
                    Toast.LENGTH_LONG,
                )
                .show()
            return
        }
        engine.setSpeechRate(rate)
        if (engine.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "word") < 0)
            Toast.makeText(this, "İngilizce telaffuz başlatılamadı", Toast.LENGTH_SHORT).show()
    }

    private fun subtitleWord(v: TextView, i: Int, e: MotionEvent, group: Boolean) {
        if (wordDialog != null) return
        val layout = v.layout ?: return
        val x = e.x - v.totalPaddingLeft + v.scrollX
        val y = e.y - v.totalPaddingTop + v.scrollY
        if (y < 0 || y >= layout.height) return
        val line = layout.getLineForVertical(y.toInt())
        if (x < layout.getLineLeft(line) || x > layout.getLineRight(line)) {
            showControls(true)
            return
        }
        val offset = layout.getOffsetForHorizontal(line, x)
        val source = v.text.toString()
        val matches = StudyTools.token.findAll(source).toList()
        val hit =
            matches.indexOfFirst { offset in it.range }.takeIf { it >= 0 }
                ?: matches.indexOfFirst { offset == it.range.last + 1 }
        if (hit < 0) {
            showControls(true)
            return
        }
        showWordCard(source, i, hit, group)
    }

    internal fun showWordCard(source: String, i: Int, hit: Int, group: Boolean = false) {
        if (wordDialog != null) return
        val matches = StudyTools.token.findAll(source).toList()
        if (hit !in matches.indices) return
        val resume = player.playWhenReady
        val gen = generation
        val sentence =
            cueAt(
                tracks.getOrNull(selected[i])?.cues.orEmpty(),
                player.currentPosition - offsets[i],
            )
        val paired =
            cueAt(
                tracks.getOrNull(selected[1 - i])?.cues.orEmpty(),
                player.currentPosition - offsets[1 - i],
            )
        stopLearning()
        player.pause()
        cancelHide()
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val selection = text("", 21f)
        val result = text("", 18f).apply { setTextColor(0xffa5ebcd.toInt()) }
        val contextLine = text(source, 15f).apply { setPadding(0, dp(12), 0, dp(6)) }
        val pairedLine =
            text(paired?.text ?: "", 15f).apply {
                setTextColor(0xffafc9c5.toInt())
                setPadding(0, 0, 0, dp(12))
            }
        val nearby =
            ContextGloss.neighbours(tracks.getOrNull(selected[i])?.cues.orEmpty(), sentence)
        val card = ContextGloss.resolve(source, hit, i == 0, nearby, paired?.text.orEmpty())
        val phraseMatch = card.phrase
        val heading =
            text("", 12f).apply {
                setTextColor(0xff9bafad.toInt())
                setPadding(0, dp(8), 0, dp(2))
            }
        val hint =
            text("", 14f).apply {
                setTextColor(0xffffda8c.toInt())
                setPadding(0, dp(4), 0, dp(4))
            }
        val idiom =
            text("", 16f).apply {
                background = surface(0xff17362f.toInt(), 12)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
        fun span(a: Int, b: Int) =
            source.substring(matches[a].range.first, matches[b].range.last + 1)
        if (phraseMatch != null) {
            val end = matches[phraseMatch.last].range.last + 1
            val punctuation =
                source.getOrNull(end)?.takeIf { it == '?' || it == '!' }?.toString().orEmpty()
            idiom.text =
                "Kalıp  ·  " +
                    span(phraseMatch.first, phraseMatch.last) +
                    punctuation +
                    "\n" +
                    phraseMatch.meaning +
                    if (card.explanation.isBlank()) "" else "\n\n" + card.explanation
        }
        listOf(selection, heading, result, hint, idiom, contextLine, pairedLine).forEach {
            content.addView(it)
        }
        var left = hit
        var right = hit
        var translated = ""
        fun translate() {
            val phrase = span(left, right)
            val single = left == hit && right == hit
            val exact =
                phraseMatch != null && left == phraseMatch.first && right == phraseMatch.last
            val reading = if (single) card.word else null
            val gloss = if (exact) phraseMatch?.meaning else reading?.meaning
            val explanation = if (exact) card.explanation else reading?.note.orEmpty()
            heading.text =
                when {
                    exact -> "Kalıbın anlamı"
                    reading != null ->
                        (if (reading.nearby) "Olası anlam" else "Bu cümlede") +
                            "  ·  " +
                            reading.type
                    else -> "Genel çeviri · Bağlam belirsiz"
                }
            idiom.visibility = if (single && phraseMatch != null) View.VISIBLE else View.GONE
            hint.text = explanation
            hint.visibility =
                if (
                    explanation.isBlank() ||
                        idiom.visibility == View.VISIBLE && card.explanation == explanation
                )
                    View.GONE
                else View.VISIBLE
            selection.text = phrase
            val marked = android.text.SpannableString(source)
            marked.setSpan(
                android.text.style.ForegroundColorSpan(0xff82edc4.toInt()),
                matches[left].range.first,
                matches[right].range.last + 1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            contextLine.text = marked
            translated = gloss.orEmpty()
            result.text = gloss ?: "Çevriliyor…"
            val token = ++wordRequest
            fun current() = token == wordRequest && wordDialog != null && generation == gen
            val needLine = paired == null && source != phrase && pairedLine.text.isBlank()
            if (gloss != null && !needLine) return
            val client =
                wordTranslator
                    ?: com.google.mlkit.nl.translate.Translation.getClient(
                            com.google.mlkit.nl.translate.TranslatorOptions.Builder()
                                .setSourceLanguage(if (i == 0) "en" else "tr")
                                .setTargetLanguage(if (i == 0) "tr" else "en")
                                .build()
                        )
                        .also { wordTranslator = it }
            client
                .downloadModelIfNeeded(
                    com.google.mlkit.common.model.DownloadConditions.Builder().build()
                )
                .addOnSuccessListener {
                    if (current()) {
                        if (gloss == null)
                            client
                                .translate(phrase)
                                .addOnSuccessListener { value ->
                                    if (current()) {
                                        translated = value
                                        result.text = value
                                    }
                                }
                                .addOnFailureListener {
                                    if (current()) result.text = "Çeviri yapılamadı"
                                }
                        if (needLine)
                            client.translate(source).addOnSuccessListener { value ->
                                if (current()) pairedLine.text = value
                            }
                    }
                }
                .addOnFailureListener {
                    if (current() && gloss == null)
                        result.text = "Çeviri modeli için ilk indirmede internet gerekli."
                }
        }
        val range = row()
        range.addButton("← Ekle") {
            if (left > 0) {
                left--
                translate()
            }
        }
        range.addButton("Tek kelime") {
            left = hit
            right = hit
            translate()
        }
        range.addButton("Ekle →") {
            if (right < matches.lastIndex) {
                right++
                translate()
            }
        }
        content.addView(range)
        if (phraseMatch != null) {
            val phrase =
                source.substring(
                    matches[phraseMatch.first].range.first,
                    matches[phraseMatch.last].range.last + 1,
                )
            content.addView(
                button("Kalıp · $phrase") {
                    left = phraseMatch.first
                    right = phraseMatch.last
                    translate()
                }
            )
        }
        fun target() = if (i == 0) selection.text.toString() else translated
        val say = row()
        say.addButton("Dinle · 1×") { speakEnglish(target(), 1f) }
        say.addButton("Yavaş · 0,7×") { speakEnglish(target(), .7f) }
        content.addView(say)
        if (card.alternatives.isNotEmpty()) {
            val other =
                text(card.alternatives, 14f).apply {
                    setTextColor(0xffbcd0ce.toInt())
                    setPadding(dp(8), dp(6), dp(8), dp(8))
                    visibility = View.GONE
                }
            val toggle = button("Sözlük anlamları  ▾") {}
            toggle.setOnClickListener {
                val expand = other.visibility != View.VISIBLE
                other.visibility = if (expand) View.VISIBLE else View.GONE
                toggle.text = if (expand) "Sözlük anlamları  ▴" else "Sözlük anlamları  ▾"
            }
            content.addView(toggle)
            content.addView(other)
        }
        if (sentence != null)
            content.addView(
                button("Cümleyle çalış") {
                    wordDialog?.setOnDismissListener { closeWord(false, gen) }
                    wordDialog?.dismiss()
                    cueActions(sentence, i)
                }
            )
        if (speech == null)
            speech =
                android.speech.tts.TextToSpeech(this) { r ->
                    speechReady = r == android.speech.tts.TextToSpeech.SUCCESS
                }
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(if (i == 0) "İngilizce → Türkçe" else "Türkçe → İngilizce")
                .setView(scrollContent(content))
                .setPositiveButton("Kapat", null)
                .create()
        wordDialog = d
        d.setOnDismissListener { closeWord(resume, gen) }
        d.show()
        if (phraseMatch != null && (group || card.word == null)) {
            left = phraseMatch.first
            right = phraseMatch.last
        } else if (group && right < matches.lastIndex) right++
        translate()
    }

    private fun startDictation(c: Cue) {
        if (dictation != null) return
        if (StudyTools.token.findAll(c.text).take(257).count() !in 1..256) {
            Toast.makeText(this, "Daha kısa bir İngilizce cümle seçin.", Toast.LENGTH_SHORT).show()
            return
        }
        stopLearning()
        player.pause()
        clearRepeat()
        val gen = generation
        val before = player.playbackParameters.speed
        val start = (c.start + offsets[0] - 180).coerceAtLeast(0L)
        val end = (c.end + offsets[0]).coerceAtLeast(start + 100L)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val input =
            EditText(this).apply {
                hint = "Duyduğun İngilizce cümleyi yaz"
                inputType =
                    android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                setMinLines(2)
                setMaxLines(5)
                setTextColor(Color.WHITE)
            }
        val report =
            text("", 16f).apply {
                setPadding(0, dp(12), 0, dp(8))
                setTextColor(0xffa5ebcd.toInt())
            }
        val stop =
            object : Runnable {
                override fun run() {
                    if (dictation == null || gen != generation || !foreground) return
                    if (
                        player.currentPosition >= end || player.playbackState == Player.STATE_ENDED
                    ) {
                        player.pause()
                        player.setPlaybackSpeed(before)
                    } else handler.postDelayed(this, 45)
                }
            }
        fun listen(rate: Float) {
            handler.removeCallbacks(stop)
            player.setPlaybackSpeed(rate)
            player.seekTo(start)
            player.play()
            handler.postDelayed(stop, 80)
        }
        val listenRow = row()
        listenRow.addButton("Dinle · 1×") { listen(1f) }
        listenRow.addButton("Yavaş · 0,75×") { listen(.75f) }
        box.addView(listenRow)
        box.addView(input)
        box.addView(
            button("Kontrol et") {
                val entered = input.text.toString()
                if (entered.isBlank()) report.text = "Önce duyduğun cümleyi yaz."
                else {
                    val score = StudyTools.score(c.text, entered)
                    report.text = buildString {
                        append("Doğruluk %${score.percent}\n\n${c.text}")
                        if (score.missing.isNotEmpty())
                            append("\nEksik veya farklı · " + score.missing.joinToString(", "))
                        if (score.extra.isNotEmpty())
                            append("\nYazdığın · " + score.extra.joinToString(", "))
                    }
                }
            }
        )
        box.addView(report)
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Dikte · ${time(c.start)}")
                .setView(scrollContent(box))
                .setNegativeButton("Kapat", null)
                .setPositiveButton("Cevabı göster", null)
                .create()
        dictation = d
        captions.forEach { it.visibility = View.INVISIBLE }
        d.setOnDismissListener {
            handler.removeCallbacks(stop)
            dictation = null
            if (generation == gen && !isDestroyed) {
                player.pause()
                player.setPlaybackSpeed(before)
                showControls(true)
            }
        }
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { report.text = c.text }
        listen(1f)
    }

    private fun closeWord(resume: Boolean, gen: Int) {
        wordRequest++
        wordDialog = null
        wordTranslator?.close()
        wordTranslator = null
        speech?.stop()
        if (resume && foreground && !isFinishing && gen == generation) player.play()
        armHide()
    }

    fun canAutoHide() =
        ::overlay.isInitialized &&
            uri != null &&
            !locked &&
            !dragging &&
            !touchingControls &&
            player.isPlaying &&
            wordDialog == null &&
            hasWindowFocus() &&
            overlay.visibility == View.VISIBLE

    fun cancelHide() {
        handler.removeCallbacks(hideTask)
        hideArmed = false
    }

    fun armHide() {
        cancelHide()
        if (canAutoHide()) {
            hideArmed = true
            handler.postDelayed(hideTask, 3000)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            touchingControls = true
            cancelHide()
            if (!locked && uri != null && portraitMode() && overlay.visibility != View.VISIBLE)
                showControls(true)
        }
        val handled = super.dispatchTouchEvent(ev)
        if (
            ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            touchingControls = false
            armHide()
        }
        return handled
    }

    fun showControls(show: Boolean) {
        overlay.visibility = if (show && !locked && uri != null) View.VISIBLE else View.GONE
        topBar.visibility = overlay.visibility
        updatePortraitControls()
        updateLoopIndicator()
        relayout()
        if (show) armHide() else cancelHide()
    }

    fun toggleFull() {
        full = !full
        requestedOrientation =
            if (full) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        showControls(!full)
        layoutVideo()
        immersive()
    }

    override fun onBackPressed() {
        if (locked) {
            locked = false
            showControls(true)
        } else if (full) toggleFull() else super.onBackPressed()
    }

    fun portraitMode() =
        !full &&
            resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_PORTRAIT

    fun updatePortraitControls() {
        if (!::centerBar.isInitialized) return
        centerBar.visibility =
            if (portraitMode() && uri != null && !locked) View.VISIBLE else overlay.visibility
    }

    private lateinit var captionWindow: ScrollView
    private lateinit var captionColumn: LinearLayout
    private lateinit var studyRow: LinearLayout
    private lateinit var speedKey: Button
    private var lastPortrait: Boolean? = null
    private var layoutPending = false
    private var loopLanguage = 0
    private var titleState = ""

    private fun relayout() {
        if (layoutPending) return
        layoutPending = true
        root.post {
            layoutPending = false
            if (!isDestroyed) {
                layoutVideo()
                place()
            }
        }
    }

    private fun clearRepeat() {
        abStart = null
        abEnd = null
        loop = false
        loopCue = null
        updateLoopIndicator()
    }

    private fun toggleSentence() {
        if (loop || abStart != null) {
            clearRepeat()
            return
        }
        val i = if (selected[0] >= 0) 0 else 1
        val cue =
            cueAt(
                tracks.getOrNull(selected[i])?.cues.orEmpty(),
                player.currentPosition - offsets[i],
            ) ?: lastCue
        if (cue == null) {
            Toast.makeText(this, "Önce altyazılı bir cümle oynatın.", Toast.LENGTH_SHORT).show()
            return
        }
        stopLearning()
        loop = true
        loopCue = cue
        loopLanguage = i
        player.seekTo((cue.start + offsets[i]).coerceAtLeast(0))
        player.play()
        updateLoopIndicator()
    }

    private fun updateLoopIndicator() {
        if (!::loopButton.isInitialized) return
        val label =
            when {
                abStart != null && abEnd != null -> "A–B döngüsü açık"
                abStart != null -> "A seçildi · B bekleniyor"
                loop && loopCue != null -> "Cümle döngüsü açık"
                else -> ""
            }
        if (titleState != label) {
            titleState = label
            loopIndicator.text = label
            loopButton.text =
                when {
                    abEnd != null -> "A–B\nAçık"
                    abStart != null -> "A–B\nB seç"
                    loop -> "Döngü\nAçık"
                    else -> "Döngü\nKapalı"
                }
            loopButton.setTextColor(if (label.isEmpty()) 0xffbfdbd6.toInt() else 0xff0e2924.toInt())
            loopButton.background =
                surface(if (label.isEmpty()) 0xff1a292c.toInt() else 0xff8be6bf.toInt(), 14)
            loopButton.contentDescription = if (label.isEmpty()) "Cümle döngüsü kapalı" else label
            relayout()
        }
        loopIndicator.visibility =
            if (uri != null && !locked && label.isNotEmpty()) View.VISIBLE else View.GONE
        val rate = player.playbackParameters.speed.toString() + "×"
        if (speedKey.text.toString() != rate) speedKey.text = rate
    }

    private fun maintainRows(portrait: Boolean) {
        if (lastPortrait == portrait) return
        lastPortrait = portrait
        for (c in captions) {
            (c.parent as? ViewGroup)?.removeView(c)
            c.translationY = 0f
            if (!portrait)
                root.addView(
                    c,
                    root.indexOfChild(view) + 1,
                    FrameLayout.LayoutParams(-1, -2, Gravity.TOP),
                )
        }
        if (portrait) arrangeLines()
        captionWindow.visibility = if (portrait && uri != null) View.VISIBLE else View.GONE
        studyRow.visibility = if (portrait) View.VISIBLE else View.GONE
        centerBar.alpha = if (portrait) .90f else .84f
    }

    private fun arrangeLines() {
        if (!::captionColumn.isInitialized || !portraitMode()) return
        val order = if (pos[0] <= pos[1]) listOf(0, 1) else listOf(1, 0)
        captionColumn.removeAllViews()
        for ((k, i) in order.withIndex()) {
            val c = captions[i]
            (c.parent as? ViewGroup)?.removeView(c)
            val gap = (kotlin.math.abs(pos[1] - pos[0]) * 32f).toInt()
            captionColumn.addView(
                c,
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = if (k == 0) 0 else dp(gap) },
            )
        }
        relayout()
    }

    private fun frame(v: View, top: Int, height: Int, gravity: Int = Gravity.TOP) {
        val lp = v.layoutParams as FrameLayout.LayoutParams
        if (lp.gravity != gravity || lp.topMargin != top || lp.height != height) {
            lp.gravity = gravity
            lp.topMargin = top
            lp.height = height
            v.layoutParams = lp
        }
    }

    fun layoutVideo() {
        if (!::centerBar.isInitialized || !::studyRow.isInitialized) return
        val rh = (root.height - root.paddingTop - root.paddingBottom).coerceAtLeast(0)
        val rw = (root.width - root.paddingLeft - root.paddingRight).coerceAtLeast(0)
        if (rw == 0 || rh == 0) return
        val portrait = portraitMode()
        maintainRows(portrait)
        updatePortraitControls()
        captionWindow.visibility = if (portrait && uri != null) View.VISIBLE else View.GONE
        val bar = (if (portrait) dp(48) else 0)
        val h =
            when {
                full -> rh
                portrait ->
                    minOf((rw * 9f / 16f).toInt(), (rh - bar - dp(202)).coerceAtLeast(dp(60)))
                else -> minOf((rw * 9f / 16f).toInt(), (rh - dp(106)).coerceAtLeast(1))
            }
        frame(view, bar, h)
        val y = bar + h
        val center = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        if (portrait) {
            frame(centerBar, y + dp(4), dp(54), center)
            centerBar.translationY = 0f
            val capStart = y + dp(64)
            val tag = if (loopIndicator.visibility == View.VISIBLE) dp(24) else 0
            val available = (rh - capStart - tag).coerceAtLeast(0)
            val capHeight =
                captionColumn.measuredHeight
                    .coerceAtLeast(dp(74))
                    .coerceAtMost((available - dp(106)).coerceAtLeast(minOf(dp(40), available)))
            frame(captionWindow, capStart, capHeight)
            frame(loopIndicator, capStart + capHeight, dp(24))
            val m = capStart + capHeight + tag + dp(4)
            frame(overlay, m, minOf(dp(226), (rh - m).coerceAtLeast(0)))
        } else {
            val oh =
                if (full) minOf((rh - dp(48)).coerceAtLeast(0), dp(118))
                else (rh - h).coerceAtLeast(0)
            frame(overlay, if (full) 0 else h, oh, if (full) Gravity.BOTTOM else Gravity.TOP)
            frame(centerBar, 0, dp(56), Gravity.CENTER)
            centerBar.translationY = ((if (full) (rh - oh) / 3 else h / 3) - rh / 2).toFloat()
            frame(loopIndicator, if (topBar.visibility == View.VISIBLE) dp(48) else dp(4), dp(23))
        }
    }

    fun place() {
        if (!::captions.isInitialized || !::overlay.isInitialized || portraitMode()) return
        val limit =
            (view.height - if (full && overlay.visibility == View.VISIBLE) overlay.height else 0)
                .coerceAtLeast(0)
        for (i in 0..1) captions[i].translationY =
            (limit - captions[i].height).coerceAtLeast(0) * pos[i]
    }

    fun audioDialog() {
        val opts = audioOptions
        if (opts.isEmpty()) {
            Toast.makeText(this, "Ses kanalı bulunamadı", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Film dili")
            .setSingleChoiceItems(
                opts
                    .mapIndexed { i, p ->
                        "${lang(p.first.getTrackFormat(p.second).language)} • ${i+1}"
                    }
                    .toTypedArray(),
                opts.indexOfFirst { it.first.isTrackSelected(it.second) },
            ) { d, i ->
                val (g, j) = opts[i]
                player.trackSelectionParameters =
                    player.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, listOf(j)))
                        .build()
                filmKey("audio")?.let {
                    prefs.edit().putString(it, g.getTrackFormat(j).language ?: "").apply()
                }
                d.dismiss()
                armHide()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    fun subtitleDialog(i: Int) {
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle(if (i == 0) "İngilizce altyazı" else "Türkçe altyazı")
            .setSingleChoiceItems(
                (listOf("Kapalı") + tracks.map { it.label }).toTypedArray(),
                selected[i] + 1,
            ) { d, j ->
                selected[i] = j - 1
                filmKey("sub$i")?.let {
                    prefs.edit().putString(it, tracks.getOrNull(j - 1)?.label ?: "OFF").apply()
                }
                lastTexts[i] = ""
                lastCue = null
                loop = false
                loopCue = null
                d.dismiss()
                armHide()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    fun speedDialog() {
        val rates = listOf(.5f, .75f, .85f, 1f, 1.25f, 1.5f, 2f)
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Oynatma hızı")
            .setItems(rates.map { "${it}x" }.toTypedArray()) { _, i ->
                player.setPlaybackSpeed(rates[i])
                filmKey("speed")?.let { prefs.edit().putFloat(it, rates[i]).apply() }
            }
            .show()
    }

    lateinit var learningStatus: TextView

    fun learningButton(label: String, action: () -> Unit) =
        button(label, action).apply {
            textSize = 13f
            setTextColor(0xff102b22.toInt())
            background =
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xffa5ebcd.toInt())
                    cornerRadius = dp(14).toFloat()
                }
        }

    fun scrollContent(content: View) =
        ScrollView(this).apply {
            if (content is LinearLayout) {
                for (i in 0 until content.childCount) {
                    val v = content.getChildAt(i)
                    if (v is Button) {
                        v.layoutParams =
                            LinearLayout.LayoutParams(-1, dp(48)).apply {
                                topMargin = dp(6)
                                bottomMargin = dp(6)
                            }
                    }
                }
            }
            isFillViewport = false
            addView(content)
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }

    private fun surface(fill: Int, radius: Int): android.graphics.drawable.Drawable {
        val shape =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(fill)
                cornerRadius = dp(radius).toFloat()
            }
        return android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x4881ffd2),
            shape,
            null,
        )
    }

    private fun replayLast() {
        val i = if (selected[0] >= 0) 0 else 1
        val c = cueAt(currentList(), player.currentPosition - offsets[i]) ?: lastCue
        if (c == null) {
            Toast.makeText(this, "Henüz bir cümle yok", Toast.LENGTH_SHORT).show()
            return
        }
        player.seekTo((c.start + offsets[i]).coerceAtLeast(0))
        player.play()
    }

    private fun lastSentence() {
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Son cümle")
            .setMessage(last.text)
            .setPositiveButton("Kopyala") { _, _ ->
                (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("Cümle", last.text))
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun repeatMenu() {
        menuDialog(
            "Döngü ve tekrar",
            listOf(
                if (loop) "Cümle döngüsü açık · Kapat" else "Cümle döngüsünü aç",
                if (abEnd != null) "A–B döngüsü açık · Düzenle" else "A–B aralığını seç",
                "Son cümleyi tekrarla",
                "Tüm döngüleri kapat",
            ),
            listOf(
                {
                    if (!loop) {
                        abStart = null
                        abEnd = null
                    }
                    toggleSentence()
                },
                { abDialog() },
                { replayLast() },
                { clearRepeat() },
            ),
        )
    }

    fun advancedMenu() {
        menuDialog(
            "Film English",
            listOf(
                "Video ve ses",
                "Altyazılar",
                "İngilizce öğrenme",
                "Döngü ve tekrar" + if (titleState.isEmpty()) " · Kapalı" else " · $titleState",
                if (AiWorkService.busy) "AI Altyazı · İşlem sürüyor" else "AI Altyazı",
                "Ayarlar ve istatistikler",
            ),
            listOf(
                {
                    menuDialog(
                        "Video ve ses",
                        listOf(
                            "Film seç",
                            "Ses kanalını değiştir",
                            "Oynatma hızı",
                            "Sığdır / doldur",
                            "Sarma süreleri",
                        ),
                        listOf(
                            { pickFilm() },
                            { audioDialog() },
                            { speedDialog() },
                            {
                                view.resizeMode =
                                    if (view.resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT)
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                                prefs.edit().putInt("resizeMode", view.resizeMode).apply()
                            },
                            { skipDialog() },
                        ),
                    )
                },
                {
                    menuDialog(
                        "Altyazılar",
                        listOf(
                            "İngilizce kanal",
                            "Türkçe kanal",
                            "Akıllı altyazı",
                            "Görünüm ve konum",
                            "SRT dosyası ekle",
                            "Geçmişte ara",
                            "Son cümle",
                        ),
                        listOf(
                            { subtitleDialog(0) },
                            { subtitleDialog(1) },
                            { smartDialog() },
                            { appearance() },
                            { pickSrt() },
                            { history() },
                            { lastSentence() },
                        ),
                    )
                },
                { learningDialog() },
                { repeatMenu() },
                { aiManager() },
                {
                    menuDialog(
                        "Ayarlar ve istatistikler",
                        listOf(
                            "Oynatıcı ayarları",
                            "Shadowing ayarları",
                            "Çalışma süresi",
                            "Görünümü sıfırla",
                        ),
                        listOf(
                            { settingsDialog() },
                            { shadowSettings() },
                            { statsDialog() },
                            { resetVisuals() },
                        ),
                    )
                },
            ),
        )
    }

    private fun resetVisuals() {
        AlertDialog.Builder(this)
            .setTitle("Görünüm sıfırlansın mı?")
            .setMessage(
                "Yazı tipi boyutu, renk, arka plan, gölge, konum ve görüntü oranı sıfırlanır. Kayıtlı dosyalar korunur."
            )
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sıfırla") { _, _ ->
                val ed = prefs.edit()
                for (i in 0..1) {
                    for (key in listOf("color", "shadow", "alpha", "size", "p")) ed.remove("$key$i")
                    captions[i].textSize = 20f
                    sizes[i] = 20f
                }
                ed.remove("resizeMode").apply()
                pos = floatArrayOf(.75f, .90f)
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                applyAppearance()
                arrangeLines()
                place()
            }
            .show()
    }

    fun learningDialog() {
        menuDialog(
            "İngilizce öğrenme",
            listOf(
                "Shadowing · Konuşma çalışmaları",
                "Shadowing · Sesli tekrar",
                "Dikte · Dinle ve yaz",
                "Akıllı altyazı",
                "Üç hızda cümle tekrarı",
                "Dinle, anla ve kontrol et",
                "Son cümle",
                "Cümle ara",
                "Shadowing ayarları",
                "Çalışmayı durdur",
            ),
            listOf(
                { practiceMenu() },
                { chooseLearning(2) },
                { chooseLearning(3) },
                { smartDialog() },
                { chooseLearning(0) },
                { chooseLearning(1) },
                { lastSentence() },
                { history() },
                { shadowSettings() },
                { stopLearning() },
            ),
        )
    }

    fun menuDialog(title: String, labels: List<String>, actions: List<() -> Unit>) {
        require(labels.size == actions.size)
        cancelHide()
        val list =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xff111b1f.toInt())
                setPadding(dp(14), dp(6), dp(14), dp(8))
            }
        val heading =
            text(title, 19f).apply {
                setTextColor(0xffa5ebcd.toInt())
                setPadding(dp(22), dp(19), dp(18), dp(12))
            }
        val scroll =
            ScrollView(this).apply {
                addView(list)
                isFillViewport = false
            }
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setCustomTitle(heading)
                .setView(scroll)
                .setNegativeButton("Kapat", null)
                .create()
        labels.forEachIndexed { i, label ->
            val entry =
                button(label) {
                        d.dismiss()
                        actions[i]()
                    }
                    .apply {
                        textSize = 15f
                        gravity = Gravity.CENTER_VERTICAL or Gravity.START
                        minimumHeight = dp(50)
                        setTextColor(0xffe0f4ef.toInt())
                        setPadding(dp(14), dp(10), dp(12), dp(10))
                        background = surface(0xff203035.toInt(), 14)
                    }
            list.addView(entry, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        }
        d.setOnDismissListener { armHide() }
        d.show()
        d.window?.apply {
            setBackgroundDrawable(
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xff111b1f.toInt())
                    cornerRadius = dp(22).toFloat()
                }
            )
            setLayout(minOf(dp(480), (resources.displayMetrics.widthPixels * .94f).toInt()), -2)
        }
    }

    private var aiScanning = false
    private var exportText: String? = null

    private fun aiFile(u: Uri, i: Int) =
        if (i == 0) FullSubtitle.file(this, u) else TurkishSubtitle.file(this, u)

    private fun aiLabel(i: Int) = if (i == 0) "İngilizce AI" else "Türkçe AI"

    private fun savedAi(u: Uri): List<Track> =
        (0..1).mapNotNull { i ->
            val cues = runCatching { AiSrt.read(aiFile(u, i)) }.getOrDefault(emptyList())
            if (cues.isEmpty()) null else Track(aiLabel(i), cues)
        }

    private fun sourceTrack(i: Int): Track? {
        val prefix = if (i == 0) "İngilizce" else "Türkçe"
        return tracks.getOrNull(selected[i])?.takeIf {
            it.label != previewLabel(i) &&
                it.cues.isNotEmpty() &&
                (it.label.startsWith(prefix) || it.label.startsWith("SRT "))
        }
            ?: tracks
                .filter {
                    it.label != previewLabel(i) &&
                        it.label.startsWith(prefix) &&
                        it.cues.isNotEmpty()
                }
                .maxByOrNull { it.cues.size }
    }

    private var displayedJob: AiRun.State? = null
    private var jobDialog: AlertDialog? = null
    private var jobLabel: TextView? = null
    private var jobProgress: ProgressBar? = null
    private lateinit var jobLine: TextView

    private fun previewLabel(i: Int) = aiLabel(i) + " · Taslak"

    private fun preview(i: Int, cues: List<Cue>, final: Boolean) {
        if (cues.isEmpty()) return
        val label = if (final) aiLabel(i) else previewLabel(i)
        val index = tracks.indexOfFirst { it.label == previewLabel(i) || it.label == aiLabel(i) }
        val follow = index < 0 || selected[i] == index
        val entry = Track(label, cues)
        if (index < 0) tracks = tracks + entry
        else tracks = tracks.toMutableList().apply { set(index, entry) }
        if (follow) {
            selected[i] = if (index < 0) tracks.lastIndex else index
            if (final) filmKey("sub$i")?.let { prefs.edit().putString(it, label).apply() }
        }
    }

    private fun syncAi() {
        val state = AiRun.current
        if (aiScanning) return
        if (state === displayedJob) {
            if (state != null && state.done && !AiWorkService.busy) AiRun.forget(state.uri)
            return
        }
        val prev = displayedJob
        displayedJob = state
        if (state == null) {
            jobLine.visibility = View.GONE
            jobDialog?.dismiss()
            return
        }
        if (state.uri == uri) {
            if (prev?.english !== state.english || prev?.enFinal != state.enFinal)
                state.english?.let { preview(0, it, state.enFinal) }
            if (prev?.turkish !== state.turkish || prev?.trFinal != state.trFinal)
                state.turkish?.let { preview(1, it, state.trFinal) }
        }
        val line = state.message
        jobLine.text = if (state.uri == uri) line else "Başka filmde altyazı üretimi sürüyor"
        jobLine.visibility = if (state.done) View.GONE else View.VISIBLE
        jobLabel?.text = line + "\nEN ${state.english?.size?:0}   ·   TR ${state.turkish?.size?:0}"
        jobProgress?.progress = state.percent
        if (state.done) {
            jobDialog?.dismiss()
            if (foreground && state.uri == uri) Toast.makeText(this, line, Toast.LENGTH_LONG).show()
            if (!AiWorkService.busy) AiRun.forget(state.uri)
        }
    }

    private fun progressDialog() {
        val current = AiRun.current ?: return
        if (jobDialog?.isShowing == true) return
        val label = text(current.message, 15f).apply { setPadding(dp(20), dp(16), dp(20), dp(12)) }
        val bar =
            ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = current.percent
            }
        jobLabel = label
        jobProgress = bar
        val layout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(label)
                addView(bar)
            }
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("AI Altyazı")
                .setView(layout)
                .setNegativeButton("Durdur", null)
                .setPositiveButton("Oynatıcıya dön", null)
                .create()
        jobDialog = d
        d.setOnDismissListener {
            jobDialog = null
            jobLabel = null
            jobProgress = null
        }
        d.show()
        d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            AiWorkService.requestStop()
            it.isEnabled = false
            label.text = "Hazır bölümler korunarak durduruluyor…"
        }
    }

    fun aiManager() {
        val u = uri ?: return
        if (aiScanning) {
            Toast.makeText(this, "Altyazılar taranıyor…", Toast.LENGTH_SHORT).show()
            return
        }
        if (AiWorkService.busy) {
            progressDialog()
            return
        }
        val en = sourceTrack(0)
        val tr = sourceTrack(1)
        val model = ModelDownloader.selected(this)
        val pending = (0..1).any { java.io.File(aiFile(u, it).path + ".checkpoint").isFile }
        val labels =
            mutableListOf(
                if (pending) "Üretime devam et · EN + TR" else "Eksikleri tamamla · EN + TR",
                "Yalnız İngilizce oluştur / aç",
                "Yalnız Türkçe oluştur / aç",
                "Model seç · ${model.title}" + if (model.ready(this)) "" else " · İndir",
            )
        val actions =
            mutableListOf<() -> Unit>(
                { runAi(true, true) },
                { runAi(true, false) },
                { runAi(false, true) },
                { ModelDownloader.show(this) },
            )
        for (i in 0..1) if (sourceTrack(i) != null) {
            labels.add(if (i == 0) "İngilizce SRT dışa aktar" else "Türkçe SRT dışa aktar")
            actions.add { exportAi(i) }
        }
        prefs.getString("$u::aiReport", null)?.let { report ->
            labels.add("Son işlem süresi")
            actions.add {
                AlertDialog.Builder(this)
                    .setTitle("Son başarılı oturum")
                    .setMessage(report)
                    .setPositiveButton("Kapat", null)
                    .show()
            }
        }
        labels.add("Bu filmin AI altyazılarını sil")
        actions.add {
            AlertDialog.Builder(this)
                .setTitle("AI altyazıları silinsin mi?")
                .setMessage(
                    "Bu filmin yapay zekâ ile oluşturulan altyazıları ve yarım işlemleri silinir. Gömülü altyazılar ve modeller korunur."
                )
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Sil") { _, _ ->
                    if (uri == u && !AiWorkService.busy) clearAi(u)
                }
                .show()
        }
        menuDialog(
            "AI Altyazı  ·  EN ${if(en!=null)"✓" else "—"}   TR ${if(tr!=null)"✓" else "—"}",
            labels,
            actions,
        )
    }

    private fun clearAi(u: Uri) {
        AiRun.forget(u)
        prefs.edit().remove("$u::aiReport").apply()
        val old = selected.map { tracks.getOrNull(it)?.label }
        for (i in 0..1) {
            val f = aiFile(u, i)
            for (suffix in
                listOf(
                    "",
                    ".partial",
                    ".checkpoint",
                    ".audio-track",
                    ".model",
                    ".window-v2",
                    ".checkpoint.bak",
                    ".checkpoint.new",
                    ".bak",
                    ".new",
                )) {
                java.io.File(f.path + suffix).delete()
            }
        }
        tracks =
            tracks.filter {
                it.label != aiLabel(0) &&
                    it.label != aiLabel(1) &&
                    it.label != previewLabel(0) &&
                    it.label != previewLabel(1)
            }
        for (i in 0..1) {
            selected[i] = tracks.indexOfFirst { it.label == old[i] }
            if (selected[i] < 0)
                selected[i] =
                    tracks.indexOfFirst {
                        it.label.startsWith(if (i == 0) "İngilizce" else "Türkçe")
                    }
            filmKey("sub$i")?.let {
                prefs.edit().putString(it, tracks.getOrNull(selected[i])?.label ?: "OFF").apply()
            }
        }
        stopLearning()
        loop = false
        loopCue = null
        lastCue = null
        lastTexts = arrayOf("", "")
        Toast.makeText(this, "AI altyazıları silindi", Toast.LENGTH_SHORT).show()
    }

    private fun exportAi(i: Int) {
        val t = sourceTrack(i) ?: return
        exportText = AiSrt.encode(t.cues)
        startActivityForResult(
            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = "application/x-subrip"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(
                    Intent.EXTRA_TITLE,
                    (fileTitle.text.toString().substringBeforeLast('.') +
                        if (i == 0) ".en.srt" else ".tr.srt"),
                )
            },
            9,
        )
    }

    private fun runAi(wantEn: Boolean, wantTr: Boolean, audioIndex: Int? = null) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 93)
        }
        val u = uri ?: return
        if (AiWorkService.busy || aiScanning) return
        val en = sourceTrack(0)
        val tr = sourceTrack(1)
        val needTr = wantTr && tr == null
        val needEn = (wantEn || needTr) && en == null
        if (!needEn && !needTr) {
            for (i in 0..1) {
                if ((i == 0 && wantEn) || (i == 1 && wantTr)) {
                    val t = sourceTrack(i) ?: continue
                    selected[i] = tracks.indexOf(t)
                    filmKey("sub$i")?.let { prefs.edit().putString(it, t.label).apply() }
                }
            }
            Toast.makeText(this, "Mevcut altyazılar hazır", Toast.LENGTH_SHORT).show()
            return
        }
        val model = ModelDownloader.modelFile(this)
        if (needEn && !ModelDownloader.selected(this).ready(this)) {
            ModelDownloader.show(this)
            return
        }
        val duration = player.duration
        if (needEn && duration <= 0) {
            Toast.makeText(this, "Film süresi henüz hazır değil", Toast.LENGTH_SHORT).show()
            return
        }
        if (needEn && audioIndex == null) {
            val audio =
                try {
                    AudioExtractor.audioTracks(this, u)
                } catch (e: Exception) {
                    Toast.makeText(this, "Ses kanalları okunamadı: ${e.message}", Toast.LENGTH_LONG)
                        .show()
                    return
                }
            if (audio.isEmpty()) {
                Toast.makeText(this, "Ses kanalı bulunamadı", Toast.LENGTH_LONG).show()
                return
            }
            val english = audio.filter { it.english }
            if (english.size == 1) {
                runAi(wantEn, wantTr, english.first().index)
                return
            }
            val choices = if (english.isNotEmpty()) english else audio.filter { it.unknown }
            if (choices.isEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("İngilizce ses bulunamadı")
                    .setMessage(
                        "Bu filmde İngilizce olarak etiketlenmiş veya dili belirtilmemiş ses kanalı yok."
                    )
                    .setPositiveButton("Tamam", null)
                    .show()
                return
            }
            val genAtChoice = generation
            AlertDialog.Builder(this)
                .setTitle(
                    if (english.isEmpty()) "İngilizce ses kanalını seç"
                    else "İngilizce ses seçenekleri"
                )
                .setItems(choices.map { it.label() }.toTypedArray()) { _, i ->
                    if (generation == genAtChoice && uri == u)
                        runAi(wantEn, wantTr, choices[i].index)
                }
                .setNegativeButton("Vazgeç", null)
                .show()
            return
        }
        stopLearning()
        if (wantEn && en != null) selected[0] = tracks.indexOf(en)
        if (wantTr && tr != null) selected[1] = tracks.indexOf(tr)
        if (needEn) player.pause()
        try {
            AiRun.start(
                applicationContext,
                u,
                model,
                duration,
                audioIndex,
                en?.cues.orEmpty(),
                needEn,
                needTr,
            )
            syncAi()
            progressDialog()
        } catch (e: Exception) {
            Toast.makeText(this, "AI servisi · ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun applyAppearance() {
        for (i in 0..1) {
            captions[i].setTextColor(
                prefs.getInt("color$i", if (i == 0) Color.WHITE else 0xffa5ebcd.toInt())
            )
            captions[i].setBackgroundColor(prefs.getInt("alpha$i", 0) shl 24)
            captions[i].setShadowLayer(prefs.getFloat("shadow$i", 5f), 1f, 1f, Color.BLACK)
        }
    }

    fun appearance() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val colors =
            intArrayOf(
                Color.WHITE,
                0xffffdf75.toInt(),
                0xffa5ebcd.toInt(),
                0xff8dc9ff.toInt(),
                0xffff9999.toInt(),
            )
        for (i in 0..1) {
            l.addView(text(if (i == 0) "İngilizce" else "Türkçe"))
            val r = row()
            colors.forEach { c ->
                r.addView(
                    button("●") {
                            prefs.edit().putInt("color$i", c).apply()
                            applyAppearance()
                        }
                        .apply { setTextColor(c) },
                    LinearLayout.LayoutParams(0, dp(44), 1f),
                )
            }
            l.addView(r)
            l.addView(text("Arka plan"))
            l.addView(
                SeekBar(this).apply {
                    max = 255
                    progress = prefs.getInt("alpha$i", 0)
                    setOnSeekBarChangeListener(
                        object : SeekBar.OnSeekBarChangeListener {
                            override fun onStartTrackingTouch(s: SeekBar) {}

                            override fun onStopTrackingTouch(s: SeekBar) {}

                            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                                if (u) {
                                    prefs.edit().putInt("alpha$i", p).apply()
                                    applyAppearance()
                                }
                            }
                        }
                    )
                }
            )
            l.addView(
                button("Gölge aç / kapat") {
                    prefs
                        .edit()
                        .putFloat("shadow$i", if (prefs.getFloat("shadow$i", 5f) > 0) 0f else 5f)
                        .apply()
                    applyAppearance()
                }
            )
        }
        l.addView(button("Boyut ve gecikme") { captionSettings() })
        l.addView(button("Konum ve mesafe") { positionDialog() })
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Altyazı görünümü")
            .setView(scrollContent(l))
            .setPositiveButton("Kapat", null)
            .show()
    }

    fun history() {
        val primary = currentList()
        val secondary =
            if (selected[0] < 0) emptyList() else tracks.getOrNull(selected[1])?.cues.orEmpty()
        val pairs = StudyTools.pairCues(primary, secondary)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val q = EditText(this).apply { hint = "Cümle ara" }
        val list = ListView(this)
        l.addView(q)
        l.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        var matches = emptyList<Cue>()
        fun refresh() {
            val term = q.text.toString()
            matches =
                primary
                    .filter { c ->
                        c.text.contains(term, true) || pairs[c]?.contains(term, true) == true
                    }
                    .take(500)
            list.adapter =
                ArrayAdapter(
                    this,
                    android.R.layout.simple_list_item_1,
                    matches.map { c -> time(c.start) + "  " + c.text + "\n" + pairs[c].orEmpty() },
                )
        }
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Altyazı geçmişi / arama")
                .setView(l)
                .setNegativeButton("Kapat", null)
                .create()
        q.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    refresh()
                }

                override fun afterTextChanged(e: android.text.Editable?) {}
            }
        )
        list.setOnItemClickListener { _, _, i, _ ->
            player.seekTo(matches[i].start)
            d.dismiss()
        }
        refresh()
        d.show()
        d.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            (resources.displayMetrics.heightPixels * 0.85f).toInt(),
        )
    }

    var learningLanguage = 0
    var shadowCount = 0
    var learningCue: Cue? = null
    var learningStage = 0
    var learningMode = 0
    var originalSpeed = 1f
    var shadowWaiting = false
    var learningGuardUntil = 0L

    fun stopLearning() {
        if (learningCue != null) player.setPlaybackSpeed(originalSpeed)
        learningCue = null
        shadowWaiting = false
    }

    fun startLearning(i: Int, chosen: Cue? = null, language: Int = if (selected[0] >= 0) 0 else 1) {
        stopLearning()
        val c = chosen
        if (c == null) {
            Toast.makeText(this, "Önce altyazılı bir cümle oynatın", Toast.LENGTH_SHORT).show()
            return
        }
        loop = false
        abStart = null
        abEnd = null
        learningCue = c
        learningLanguage = language
        shadowCount = 0
        learningMode = i
        learningStage = 0
        originalSpeed = player.playbackParameters.speed
        player.setPlaybackSpeed(
            if (i == 0) .75f else if (i == 2) prefs.getFloat("shadowSpeed", .85f) else 1f
        )
        player.seekTo((c.start + offsets[learningLanguage] - 500).coerceAtLeast(0))
        learningGuardUntil = SystemClock.elapsedRealtime() + 500
        player.play()
        showControls(true)
    }

    private var practice: SpeechPractice? = null
    private var pendingVoice = -1

    private fun notice(value: String) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show()
    }

    private var lesson = Lesson.NORMAL

    private fun practiceMenu() {
        val modes = Lesson.values().toList()
        menuDialog(
            "Konuşma çalışması",
            modes.map { it.title },
            modes.map { m ->
                {
                    lesson = m
                    requestPractice()
                }
            },
        )
    }

    private fun beginPractice(lines: List<Cue>, pos: Int) {
        fun launch(list: List<Cue>, start: Int, roles: Set<Int>) {
            clearRepeat()
            captions.forEach { it.visibility = View.INVISIBLE }
            practice =
                SpeechPractice(this, list, start, lesson, roles) {
                        practice = null
                        showControls(true)
                    }
                    .also { it.show() }
        }
        if (lesson != Lesson.ROLE) {
            launch(lines, pos, emptySet())
            return
        }
        val part = lines.drop(pos).take(16)
        if (part.size < 2) {
            notice("Diyalog için daha erken bir cümle seç.")
            return
        }
        val selectedRoles = BooleanArray(part.size) { it % 2 == 1 }
        val dialog =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Senin repliklerini işaretle")
                .setMultiChoiceItems(
                    part.map { time(it.start) + "  " + it.text }.toTypedArray(),
                    selectedRoles,
                ) { _, i, checked ->
                    selectedRoles[i] = checked
                }
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Başla", null)
                .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val roles = part.indices.filter { selectedRoles[it] }.toSet()
            if (roles.isEmpty() || roles.size == part.size)
                notice("Kendin ve diğer karakter için en az birer replik bırak.")
            else {
                dialog.dismiss()
                launch(part, 0, roles)
            }
        }
    }

    private fun requestPractice() {
        if (AiWorkService.busy) {
            notice("Altyazı üretimi bitince tekrar dene.")
            return
        }
        if (tracks.getOrNull(selected[0])?.cues.isNullOrEmpty()) {
            notice("Önce İngilizce altyazıyı seç.")
            return
        }
        if (!ModelDownloader.selected(this).ready(this)) {
            ModelDownloader.show(this)
            return
        }
        stopLearning()
        player.pause()
        if (
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingVoice = generation
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 951)
        } else chooseLearning(4)
    }

    override fun onRequestPermissionsResult(
        code: Int,
        names: Array<out String>,
        results: IntArray,
    ) {
        super.onRequestPermissionsResult(code, names, results)
        if (code == 951 && pendingVoice == generation) {
            pendingVoice = -1
            if (results.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED)
                chooseLearning(4)
            else
                notice("Değerlendirme için mikrofon izni gerekli. Klasik Shadowing kullanılabilir.")
        }
    }

    fun chooseLearning(mode: Int) {
        val source =
            if (mode == 3 || mode == 4) tracks.getOrNull(selected[0])?.cues.orEmpty()
            else currentList()
        val hard = mode == 4 && lesson == Lesson.HARD
        val saved =
            if (hard) prefs.getStringSet(PracticeTools.folder(uri.toString()), emptySet()).orEmpty()
            else emptySet()
        val cues =
            if (mode == 4)
                source.filter {
                    PracticeTools.eligible(it) && (!hard || PracticeTools.key(it) in saved)
                }
            else source
        if (cues.isEmpty()) {
            notice(
                if (hard) "Bu film ve altyazıda kayıtlı zor cümle yok."
                else "Uygun bir altyazı seçin."
            )
            return
        }
        stopLearning()
        player.pause()
        val t = player.currentPosition - offsets[if (selected[0] >= 0) 0 else 1]
        val index = cues.indexOfLast { it.start <= t }.coerceAtLeast(0)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val q =
            EditText(this).apply {
                hint = "Cümle ara"
                isSingleLine = true
            }
        val list = ListView(this)
        l.addView(q)
        l.addView(list, LinearLayout.LayoutParams(-1, dp(180)))
        var matches = cues
        fun refresh() {
            val term = q.text.toString()
            matches = if (term.isBlank()) cues else cues.filter { it.text.contains(term, true) }
            list.adapter =
                ArrayAdapter(
                    this,
                    android.R.layout.simple_list_item_1,
                    matches.map { time(it.start) + "  " + it.text },
                )
            if (term.isBlank()) list.setSelection((index - 2).coerceAtLeast(0))
        }
        val d =
            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Çalışacağın cümleyi seç")
                .setView(l)
                .setNegativeButton("İptal", null)
                .create()
        q.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    refresh()
                }

                override fun afterTextChanged(e: android.text.Editable?) {}
            }
        )
        list.setOnItemClickListener { _, _, i, _ ->
            val chosen = matches[i]
            d.dismiss()
            if (mode == 4) {
                beginPractice(cues, cues.indexOf(chosen))
            } else if (mode == 3) startDictation(chosen) else startLearning(mode, chosen)
        }
        refresh()
        d.show()
    }

    fun cueActions(c: Cue, i: Int) {
        stopLearning()
        player.pause()
        val labels =
            mutableListOf(
                "Tekrar dinle",
                "Yavaş tekrar",
                "Shadowing",
                "Akıllı öğrenme",
                "Shadowing ayarları",
            )
        val actions =
            mutableListOf<() -> Unit>(
                {
                    player.seekTo((c.start + offsets[i] - 500).coerceAtLeast(0))
                    player.play()
                },
                { startLearning(0, c, i) },
                { startLearning(2, c, i) },
                { startLearning(1, c, i) },
                { shadowSettings() },
            )
        if (i == 0) {
            labels.add("Dikte")
            actions.add { startDictation(c) }
        }
        labels.add("Filme devam")
        actions.add { player.play() }
        menuDialog(c.text, labels, actions)
    }

    fun shadowSettings() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun choice(label: String, values: List<String>, index: Int, save: (Int) -> Unit) {
            l.addView(text(label, 16f))
            val sp = spinner()
            l.addView(sp, LinearLayout.LayoutParams(-1, dp(48)))
            options(sp, values, save)
            sp.setSelection(index)
        }
        val counts = listOf(1, 3, 5, 10)
        choice(
            "Tekrar sayısı",
            counts.map { it.toString() },
            counts.indexOf(prefs.getInt("shadowCount", 3)).coerceAtLeast(0),
        ) {
            prefs.edit().putInt("shadowCount", counts[it]).apply()
        }
        val waits = listOf(3, 5, 8, 10, 15)
        choice(
            "Konuşma süresi (sn)",
            waits.map { it.toString() },
            waits.indexOf(prefs.getInt("shadowWait", 5)).coerceAtLeast(0),
        ) {
            prefs.edit().putInt("shadowWait", waits[it]).apply()
        }
        val speeds = listOf(.75f, .85f, 1f)
        choice(
            "Dinleme hızı",
            speeds.map { "${it}x" },
            speeds.indexOf(prefs.getFloat("shadowSpeed", .85f)).coerceAtLeast(0),
        ) {
            prefs.edit().putFloat("shadowSpeed", speeds[it]).apply()
        }
        l.addView(
            CheckBox(this).apply {
                text = "Bitince filme devam et"
                isChecked = prefs.getBoolean("shadowAuto", false)
                setOnCheckedChangeListener { _, v ->
                    prefs.edit().putBoolean("shadowAuto", v).apply()
                }
            }
        )
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Shadowing ayarları")
            .setView(scrollContent(l))
            .setPositiveButton("Kapat", null)
            .show()
    }

    fun learningTick(t: Long) {
        val c = learningCue ?: return
        val offset = offsets[learningLanguage]
        if (shadowWaiting || SystemClock.elapsedRealtime() < learningGuardUntil) return
        if (t < c.end + offset + 250) return
        if (learningMode == 2) {
            shadowWaiting = true
            player.pause()
            shadowCount++
            val wait = prefs.getInt("shadowWait", 5)
            val count = prefs.getInt("shadowCount", 3)
            val d =
                AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle("Şimdi sesli tekrar et • $shadowCount/$count")
                    .setMessage(c.text)
                    .setPositiveButton("Bitir") { _, _ ->
                        stopLearning()
                        player.play()
                    }
                    .setNegativeButton("Tekrar") { _, _ ->
                        shadowWaiting = false
                        player.seekTo((c.start + offset - 500).coerceAtLeast(0))
                        learningGuardUntil = SystemClock.elapsedRealtime() + 500
                        player.play()
                    }
                    .setOnCancelListener { stopLearning() }
                    .create()
            d.show()
            handler.postDelayed(
                {
                    if (d.isShowing && learningCue === c && shadowWaiting && foreground) {
                        d.dismiss()
                        if (shadowCount >= count) {
                            stopLearning()
                            if (prefs.getBoolean("shadowAuto", false)) player.play()
                        } else {
                            shadowWaiting = false
                            player.seekTo((c.start + offset - 500).coerceAtLeast(0))
                            learningGuardUntil = SystemClock.elapsedRealtime() + 500
                            player.play()
                        }
                    }
                },
                wait * 1000L,
            )
            return
        }
        learningStage++
        if (learningStage >= 3) {
            stopLearning()
            return
        }
        if (learningMode == 0) player.setPlaybackSpeed(if (learningStage == 1) .9f else 1f)
        player.seekTo((c.start + offset - 500).coerceAtLeast(0))
    }

    var abStart: Long? = null
    var abEnd: Long? = null

    fun abDialog() {
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("A–B tekrar")
            .setItems(
                arrayOf("A: başlangıcı işaretle", "B: bitişi işaretle ve tekrarla", "A–B kapat")
            ) { _, i ->
                when (i) {
                    0 -> {
                        stopLearning()
                        clearRepeat()
                        abStart = player.currentPosition
                    }
                    1 -> {
                        val a = abStart
                        if (a != null && player.currentPosition >= a + 200) {
                            stopLearning()
                            loop = false
                            abEnd = player.currentPosition
                            player.seekTo(a)
                            player.play()
                        } else
                            Toast.makeText(
                                    this,
                                    "A noktasından en az 0,2 sn ileri gidin.",
                                    Toast.LENGTH_SHORT,
                                )
                                .show()
                    }
                    2 -> {
                        abStart = null
                        abEnd = null
                    }
                }
            }
            .show()
    }

    fun pickSrt() {
        if (uri == null) return
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            8,
        )
    }

    fun importSrt(u: Uri) {
        val gen = generation
        thread {
            try {
                val raw =
                    contentResolver.openInputStream(u)?.bufferedReader()?.use { it.readText() }
                        ?: error("Dosya açılamadı")
                val re =
                    Regex(
                        "(\\d{2}:\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{2}:\\d{2}:\\d{2}[,.]\\d{3})"
                    )
                fun ms(v: String): Long {
                    val a = v.split(':', ',', '.').map { it.toLong() }
                    return ((a[0] * 60 + a[1]) * 60 + a[2]) * 1000 + a[3]
                }
                val cues =
                    raw.replace("\r", "")
                        .split(Regex("\\n\\s*\\n"))
                        .mapNotNull { b ->
                            val m = re.find(b) ?: return@mapNotNull null
                            val a = ms(m.groupValues[1])
                            val e = ms(m.groupValues[2])
                            val t = b.substring(m.range.last + 1).trim()
                            if (e > a && t.isNotBlank()) Cue(a, e, t) else null
                        }
                        .sortedBy { it.start }
                runOnUiThread {
                    if (gen == generation) {
                        if (cues.isEmpty())
                            Toast.makeText(this, "Geçerli SRT bulunamadı", Toast.LENGTH_SHORT)
                                .show()
                        else {
                            tracks = tracks + Track("SRT ${u.lastPathSegment}", cues)
                            AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                                .setTitle("Altyazı kanalı")
                                .setItems(arrayOf("İngilizce", "Türkçe")) { _, i ->
                                    selected[i] = tracks.lastIndex
                                }
                                .show()
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "SRT: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var watchedMs = 0L
    var statsClock = 0L

    fun statsTick() {
        val now = SystemClock.elapsedRealtime()
        if (statsClock > 0 && player.isPlaying) watchedMs += (now - statsClock).coerceIn(0, 250)
        statsClock = now
        if (watchedMs >= 5000) {
            prefs.edit().putLong("studyMs", prefs.getLong("studyMs", 0) + watchedMs).apply()
            watchedMs = 0
        }
    }

    fun statsDialog() {
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Çalışma istatistikleri")
            .setMessage(
                "Toplam oynatma süresi: " +
                    time(prefs.getLong("studyMs", 0) + watchedMs) +
                    "\nBu film: " +
                    time(player.currentPosition)
            )
            .setPositiveButton("Kapat", null)
            .show()
    }

    fun cueAt(cues: List<Cue>, t: Long): Cue? {
        var lo = 0
        var hi = cues.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].start <= t) {
                best = mid
                lo = mid + 1
            } else hi = mid - 1
        }
        return if (best >= 0) cues[best].takeIf { it.end > t } else null
    }

    fun settingsDialog() {
        val labels =
            arrayOf(
                "Film seç",
                "Sarma ayarı",
                "Altyazı konumu",
                "Altyazı boyutu / gecikme",
                "Sığdır / doldur",
                "Kanal bilgileri",
            )
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Film English")
            .setItems(labels) { _, i ->
                when (i) {
                    0 -> pickFilm()
                    1 -> skipDialog()
                    2 -> positionDialog()
                    3 -> captionSettings()
                    4 ->
                        view.resizeMode =
                            if (view.resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT)
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    5 ->
                        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                            .setMessage(status.text)
                            .setPositiveButton("Tamam", null)
                            .show()
                }
            }
            .show()
    }

    fun captionSettings() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (i in 0..1) {
            l.addView(text(if (i == 0) "İngilizce" else "Türkçe", 18f))
            fun adjust(label: String, value: () -> String, change: (Int) -> Unit) {
                l.addView(text(label))
                val r = row()
                val v = text(value(), 16f).apply { gravity = Gravity.CENTER }
                r.addButton("−") {
                    change(-1)
                    v.text = value()
                }
                r.addView(v, LinearLayout.LayoutParams(0, dp(48), 2f))
                r.addButton("+") {
                    change(1)
                    v.text = value()
                }
                l.addView(r)
            }
            adjust("Yazı boyutu", { sizes[i].toInt().toString() }) { d ->
                sizes[i] = (sizes[i] + d).coerceIn(12f, 48f)
                captions[i].textSize = sizes[i]
                saveCaptionSettings()
                place()
            }
            adjust("Gecikme (100 ms)", { "${offsets[i]} ms" }) { d ->
                offsets[i] = (offsets[i] + d * 100L).coerceIn(-30000L, 30000L)
                saveCaptionSettings()
            }
        }
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Altyazı ayarları")
            .setView(scrollContent(l))
            .setPositiveButton("Kapat", null)
            .show()
    }

    fun time(ms: Long): String {
        val n = ms.coerceAtLeast(0) / 1000
        return "%02d:%02d:%02d".format(n / 3600, n / 60 % 60, n % 60)
    }

    fun immersive() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { c ->
                if (full) {
                    c.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    c.hide(WindowInsets.Type.systemBars())
                } else c.show(WindowInsets.Type.systemBars())
            }
        } else window.decorView.systemUiVisibility = if (full) 5894 else 1792
        root.requestApplyInsets()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            immersive()
            armHide()
        } else cancelHide()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        root.post {
            layoutVideo()
            place()
            immersive()
        }
    }

    fun jump(s: Int) {
        player.seekTo(
            (player.currentPosition + s * 1000L).coerceIn(
                0,
                player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE,
            )
        )
        if (!locked) showControls(true)
    }

    fun savePositions() {
        arrangeLines()
        prefs.edit().putFloat("p0", pos[0]).putFloat("p1", pos[1]).apply()
    }

    fun positionDialog() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (i in 0..1) {
            l.addView(text("Altyazı ${i+1}"))
            l.addView(
                SeekBar(this).apply {
                    max = 100
                    progress = (pos[i] * 100).toInt()
                    setOnSeekBarChangeListener(
                        object : SeekBar.OnSeekBarChangeListener {
                            override fun onStartTrackingTouch(s: SeekBar) {}

                            override fun onStopTrackingTouch(s: SeekBar) {
                                savePositions()
                            }

                            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                                if (u) {
                                    pos[i] = p / 100f
                                    place()
                                }
                            }
                        }
                    )
                }
            )
        }
        l.addView(
            button("İkisi altta") {
                pos = floatArrayOf(.78f, .91f)
                place()
                savePositions()
            }
        )
        l.addView(
            button("Yer değiştir") {
                pos = floatArrayOf(pos[1], pos[0])
                place()
                savePositions()
            }
        )
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Altyazı konumu")
            .setView(scrollContent(l))
            .setPositiveButton("Tamam", null)
            .show()
    }

    fun skipDialog() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val a =
            EditText(this).apply {
                inputType = 2
                setText(back.toString())
            }
        val b =
            EditText(this).apply {
                inputType = 2
                setText(forward.toString())
            }
        l.addView(text("Geri (saniye)"))
        l.addView(a)
        l.addView(text("İleri (saniye)"))
        l.addView(b)
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setView(scrollContent(l))
            .setPositiveButton("Kaydet") { _, _ ->
                back = (a.text.toString().toIntOrNull() ?: 5).coerceIn(1, 120)
                forward = (b.text.toString().toIntOrNull() ?: 10).coerceIn(1, 120)
                prefs.edit().putInt("back", back).putInt("forward", forward).apply()
                backButton.text = "−${back} sn"
                forwardButton.text = "+${forward} sn"
            }
            .show()
    }

    fun lang(s: String?) =
        when (s?.lowercase()) {
            "eng",
            "en" -> "İngilizce"
            "tur",
            "tr" -> "Türkçe"
            else -> s ?: "Dil bilinmiyor"
        }

    fun updateAudio(t: Tracks) {
        val opts =
            t.groups
                .filter { it.type == C.TRACK_TYPE_AUDIO }
                .flatMap { g ->
                    (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it }
                }
        audioOptions = opts
        val labels =
            opts.mapIndexed { i, p ->
                "${lang(p.first.getTrackFormat(p.second).language)} • ${i+1}"
            }
        val signature =
            opts.map { it.first.mediaTrackGroup.id + ":" + it.second }.joinToString("|") +
                labels.joinToString("|")
        val actual = opts.indexOfFirst { it.first.isTrackSelected(it.second) }
        audioSignature = signature
    }

    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        super.onActivityResult(r, c, d)
        if (r == 9) {
            val payload = exportText
            exportText = null
            if (c == RESULT_OK && payload != null) {
                try {
                    val dest = d?.data ?: error("Dosya seçilmedi")
                    contentResolver.openOutputStream(dest, "wt")?.use {
                        it.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Dosya açılamadı")
                    Toast.makeText(this, "SRT kaydedildi", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "SRT: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        if (r == 8 && c == RESULT_OK) {
            d?.data?.let { importSrt(it) }
            return
        }
        if (r != 7 || c != RESULT_OK) return
        val u = d?.data ?: return
        saveFilm()
        stopLearning()
        abStart = null
        abEnd = null
        uri = u
        displayedJob = null
        jobLine.visibility = View.GONE
        welcome.visibility = View.GONE
        view.visibility = View.VISIBLE
        prefs.edit().putString("recent_uri", u.toString()).apply()
        showControls(true)
        layoutVideo()
        fileTitle.text = u.lastPathSegment?.substringAfterLast('/') ?: "Film English"
        try {
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
        val gen = ++generation
        aiScanning = true
        tracks = emptyList()
        selected = intArrayOf(-1, -1)
        lastCue = null
        loop = false
        loopCue = null
        lastTexts = arrayOf("", "")
        last.text = "Son cümle"
        choices.forEach { options(it, listOf("Taranıyor…")) {} }
        audioOptions = emptyList()
        audioSignature = ""
        player.setMediaItem(MediaItem.fromUri(u))
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .setPreferredAudioLanguage(prefs.getString("$u::audio", "eng") ?: "eng")
                .build()
        player.setPlaybackSpeed(prefs.getFloat("$u::speed", 1f))
        player.prepare()
        player.seekTo(prefs.getLong(u.toString(), 0))
        player.play()
        status.text = "Gömülü altyazılar taranıyor…"
        thread {
            try {
                val result =
                    (runCatching { Mp4Text.extract(this, u).ifEmpty { extract(u) } }
                        .getOrElse { runCatching { extract(u) }.getOrDefault(emptyList()) }) +
                        savedAi(u)
                runOnUiThread {
                    if (gen == generation) {
                        aiScanning = false
                        tracks = result
                        for (i in 0..1) {
                            val target = if (i == 0) "İngilizce" else "Türkçe"
                            val best =
                                result.indices
                                    .filter { result[it].label.startsWith(target) }
                                    .maxByOrNull { result[it].cues.size } ?: -1
                            val saved = prefs.getString("$u::sub$i", null)
                            selected[i] =
                                if (saved == "OFF") -1
                                else if (saved != null)
                                    result.indexOfFirst { it.label == saved }.takeIf { it >= 0 }
                                        ?: best
                                else best
                        }
                        status.text =
                            "${result.size} gömülü metin kanalı • ${result.sumOf{it.cues.size}} cümle"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (gen == generation) {
                        aiScanning = false
                        status.text = "Altyazı okuma hatası: ${e.message}"
                    }
                }
            }
        }
    }

    fun extract(u: Uri): List<Track> {
        val result = mutableListOf<Track>()
        val ex = MediaExtractor()
        try {
            ex.setDataSource(this, u, null)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (
                    mime != "application/x-quicktime-tx3g" &&
                        mime != "text/3gpp" &&
                        mime != "application/tx3g"
                )
                    continue
                ex.selectTrack(i)
                ex.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val cues = mutableListOf<Cue>()
                val buf = java.nio.ByteBuffer.allocate(1024 * 1024)
                var previous: Pair<Long, String>? = null
                while (true) {
                    buf.clear()
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0) break
                    val time = ex.sampleTime / 1000
                    previous?.let {
                        if (it.second.isNotBlank() && time > it.first)
                            cues.add(Cue(it.first, time, it.second))
                    }
                    val len =
                        if (n >= 2)
                            ((buf.get(0).toInt() and 255) shl 8) + (buf.get(1).toInt() and 255)
                        else 0
                    val bytes = ByteArray(len.coerceAtMost((n - 2).coerceAtLeast(0)))
                    if (bytes.isNotEmpty()) {
                        buf.position(2)
                        buf.get(bytes)
                    }
                    val str =
                        if (
                            bytes.size >= 2 &&
                                ((bytes[0].toInt() and 255) == 254 ||
                                    (bytes[0].toInt() and 255) == 255)
                        )
                            String(bytes, Charsets.UTF_16)
                        else String(bytes, Charsets.UTF_8)
                    previous = time to str.trim()
                    if (!ex.advance()) break
                }
                previous?.let {
                    if (it.second.isNotBlank()) cues.add(Cue(it.first, it.first + 3000, it.second))
                }
                ex.unselectTrack(i)
                result.add(
                    Track(
                        "${lang(if(f.containsKey(MediaFormat.KEY_LANGUAGE))f.getString(MediaFormat.KEY_LANGUAGE) else null)} #${i+1} (${cues.size})",
                        cues,
                    )
                )
            }
        } finally {
            ex.release()
        }
        return result
    }

    fun currentList() =
        tracks.getOrNull(selected[0])?.cues ?: tracks.getOrNull(selected[1])?.cues ?: emptyList()

    fun navigate(dir: Int) {
        val l = currentList()
        if (l.isEmpty()) {
            Toast.makeText(this, "Altyazı seçilmedi", Toast.LENGTH_SHORT).show()
            return
        }
        val slot = if (selected[0] >= 0) 0 else 1
        val t = player.currentPosition - offsets[slot]
        val c =
            if (dir < 0) l.lastOrNull { it.start < t - 350 }
            else l.firstOrNull { it.start > t + 350 }
        c?.let {
            player.seekTo((it.start + offsets[slot]).coerceAtLeast(0))
            lastCue = it
            if (loop) {
                loopCue = it
                loopLanguage = slot
            }
        }
    }

    val tick =
        object : Runnable {
            override fun run() {
                val t = player.currentPosition
                syncAi()
                updateLoopIndicator()
                if (!hideArmed && canAutoHide()) armHide()
                statsTick()
                if (::learningStatus.isInitialized) {
                    learningStatus.visibility = if (learningCue != null) View.VISIBLE else View.GONE
                    learningStatus.text =
                        when (learningMode) {
                            2 -> if (shadowWaiting) "Şimdi sen konuş" else "Shadowing • Dinle"
                            1 ->
                                listOf(
                                    "Dinle • Altyazısız",
                                    "Anla • İngilizce",
                                    "Kontrol et • Çift altyazı",
                                )[learningStage.coerceIn(0, 2)]
                            else -> "Akıllı tekrar • ${learningStage+1}/3"
                        }
                }
                if (SystemClock.elapsedRealtime() - lastSave >= 5000) {
                    lastSave = SystemClock.elapsedRealtime()
                    saveFilm()
                }
                clock.text = "${time(t)} / ${time(player.duration)}"
                for (i in 0..1) {
                    val c = cueAt(tracks.getOrNull(selected[i])?.cues.orEmpty(), t - offsets[i])
                    if (captions[i].text.toString() != (c?.text ?: "")) {
                        captions[i].text = c?.text ?: ""
                        if (portraitMode()) captionWindow.scrollTo(0, 0)
                    }
                    captions[i].visibility =
                        if (
                            c == null ||
                                uri == null ||
                                practice != null ||
                                dictation != null ||
                                (i == 1 &&
                                    learningCue == null &&
                                    !StudyTools.showTranslation(
                                        smartMode,
                                        !player.playWhenReady,
                                        t - offsets[1] - c.start,
                                        cueAt(
                                            tracks.getOrNull(selected[0])?.cues.orEmpty(),
                                            t - offsets[0],
                                        ) != null,
                                    )) ||
                                (learningCue != null &&
                                    learningMode == 1 &&
                                    (learningStage == 0 || learningStage == 1 && i == 1))
                        )
                            View.INVISIBLE
                        else View.VISIBLE
                    if (c != null) {
                        lastTexts[i] = c.text
                        if (i == 0 || selected[0] < 0) lastCue = c
                    }
                }
                last.text = lastTexts.joinToString("\n").ifBlank { "Son cümle —" }
                learningTick(t)
                if (abEnd?.let { t >= it } == true) abStart?.let { player.seekTo(it) }
                if (loop && loopCue != null && t >= loopCue!!.end + offsets[loopLanguage])
                    player.seekTo((loopCue!!.start + offsets[loopLanguage]).coerceAtLeast(0))
                if (!dragging && player.duration > 0)
                    seek.progress = (1000 * t / player.duration).toInt()
                place()
                handler.postDelayed(this, 100)
            }
        }
    var foreground = true

    override fun onResume() {
        super.onResume()
        foreground = true
    }

    override fun onPause() {
        foreground = false
        practice?.close()
        dictation?.dismiss()
        speech?.stop()
        stopLearning()
        super.onPause()
        saveFilm()
        player.pause()
    }

    override fun onDestroy() {
        practice?.close()
        dictation?.dismiss()
        jobDialog?.dismiss()
        AiProtection.watching = false
        wordDialog?.setOnDismissListener(null)
        wordDialog?.dismiss()
        closeWord(false, generation)
        speech?.shutdown()
        speech = null
        handler.removeCallbacksAndMessages(null)
        player.release()
        super.onDestroy()
    }
}
