package com.filmenglish.player

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.widget.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object ModelDownloader {
    data class Model(val id: String, val title: String, val mb: Int, val sha: String) {
        val name = "ggml-$id.en-q5_1.bin"

        fun file(ctx: Context) = File(File(ctx.filesDir, "models"), name)

        fun ready(ctx: Context) = file(ctx).length() in (mb - 1) * 1_000_000L..(mb + 1) * 1_000_000L
    }

    private val small =
        Model(
            "small",
            "Small.en · Kalite",
            190,
            "bfdff4894dcb76bbf647d56263ea2a96645423f1669176f4844a1bf8e478ad30",
        )
    private val base =
        Model(
            "base",
            "Base.en · Dengeli",
            60,
            "4baf70dd0d7c4247ba2b81fafd9c01005ac77c2f9ef064e00dcf195d0e2fdd2f",
        )
    private val tiny =
        Model(
            "tiny",
            "Tiny.en · Hız",
            32,
            "c77c5766f1cef09b6b7d47f21b546cbddd4157886b3b5d6d4f709e91e66c7c2b",
        )
    private val models = listOf(small, base, tiny)
    private val busy = AtomicBoolean()

    private fun prefs(c: Context) = c.getSharedPreferences("settings", 0)

    fun selected(c: Context): Model {
        val id = prefs(c).getString("asrModel", "small")
        if (id != "auto") return models.firstOrNull { it.id == id } ?: small
        val limited =
            (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        val rank = if (limited) listOf(tiny, base, small) else listOf(base, small, tiny)
        return rank.firstOrNull { it.ready(c) } ?: rank.first()
    }

    fun modelFile(c: Context) = selected(c).file(c)

    fun show(a: Activity) {
        if (busy.get()) {
            Toast.makeText(a, "İndirme sürüyor", Toast.LENGTH_SHORT).show()
            return
        }
        val id = prefs(a).getString("asrModel", "small")
        val rows =
            models.map { it.title + "  ·  " + if (it.ready(a)) "Hazır" else "İndir ~${it.mb} MB" } +
                "Otomatik · Yüklü modellerden seç"
        AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("İngilizce konuşma modeli")
            .setSingleChoiceItems(
                rows.toTypedArray(),
                (models.map { it.id } + "auto").indexOf(id),
            ) { d, i ->
                d.dismiss()
                val m = models.getOrNull(i)
                if (m == null || m.ready(a)) {
                    prefs(a).edit().putString("asrModel", m?.id ?: "auto").apply()
                    val chosen = selected(a)
                    if (!chosen.ready(a)) confirm(a, chosen, true)
                    else Toast.makeText(a, chosen.title, Toast.LENGTH_SHORT).show()
                } else confirm(a, m, false)
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun confirm(a: Activity, m: Model, auto: Boolean) {
        AlertDialog.Builder(a)
            .setTitle(m.title)
            .setMessage(
                "Yaklaşık ${m.mb} MB indirilecek. Model çevrimdışı çalışır. Daha küçük modeller bazı sözcükleri kaçırabilir. Diğer modeller ve tamamlanmış altyazılar korunur."
            )
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("İndir ve kullan") { _, _ -> download(a, m, auto) }
            .show()
    }

    /** Verify on the worker thread, including existing V4.1 models. */
    fun verify(c: Context, f: File, cancel: () -> Boolean) {
        val m = models.first { it.name == f.name }
        val key = "verified." + f.name
        val mark = "${f.length()}:${f.lastModified()}:${m.sha}"
        if (f.isFile && prefs(c).getString(key, null) == mark) return
        val sha = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65536)
        f.inputStream().use { stream ->
            while (true) {
                if (cancel()) throw java.util.concurrent.CancellationException()
                val n = stream.read(buf)
                if (n < 0) break
                sha.update(buf, 0, n)
            }
        }
        if (hex(sha) != m.sha) {
            f.renameTo(File(f.path + ".invalid"))
            error("Model dosyası hasarlı. AI Altyazı menüsünden tekrar indirin.")
        }
        prefs(c).edit().putString(key, mark).apply()
    }

    private fun hex(sha: MessageDigest) =
        sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun download(a: Activity, m: Model, auto: Boolean) {
        if (!busy.compareAndSet(false, true)) return
        val cancel = AtomicBoolean()
        val label =
            TextView(a).apply {
                text = "Bağlanıyor…"
                setPadding(40, 28, 40, 28)
            }
        val dialog =
            AlertDialog.Builder(a)
                .setTitle(m.title)
                .setView(label)
                .setCancelable(false)
                .setNegativeButton("İptal", null)
                .show()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            cancel.set(true)
            label.text = "İptal ediliyor…"
            it.isEnabled = false
        }
        thread {
            val f = m.file(a)
            val part = File(f.path + ".part")
            var conn: HttpURLConnection? = null
            val msg =
                try {
                    f.parentFile!!.mkdirs()
                    check(f.parentFile!!.usableSpace > (m.mb + 12) * 1_000_000L) {
                        "Yeterli boş alan yok."
                    }
                    val net =
                        URL("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/${m.name}")
                            .openConnection() as HttpURLConnection
                    conn = net
                    net.connectTimeout = 20000
                    net.readTimeout = 25000
                    net.instanceFollowRedirects = true
                    check(net.responseCode == 200) { "İndirme hatası ${net.responseCode}" }
                    var count = 0L
                    val sha = MessageDigest.getInstance("SHA-256")
                    net.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(65536)
                            while (true) {
                                check(!cancel.get()) { "İndirme iptal edildi." }
                                val n = input.read(buf)
                                if (n < 0) break
                                count += n
                                check(count < (m.mb + 2) * 1_000_000L) { "Beklenmeyen boyut" }
                                sha.update(buf, 0, n)
                                out.write(buf, 0, n)
                                if (count / 1_000_000 != (count - n) / 1_000_000) {
                                    val mb = count / 1_000_000
                                    a.runOnUiThread {
                                        if (!a.isDestroyed) label.text = "$mb / ~${m.mb} MB"
                                    }
                                }
                            }
                            out.fd.sync()
                        }
                    }
                    check(!cancel.get()) { "İptal edildi." }
                    check(hex(sha) == m.sha) { "İndirilen dosya doğrulanamadı." }
                    check(part.renameTo(f)) { "Model kaydedilemedi." }
                    prefs(a).edit().putString("asrModel", if (auto) "auto" else m.id).apply()
                    "Model hazır. Oluşturmayı AI Altyazı menüsünden başlatın."
                } catch (e: Exception) {
                    e.message ?: "İndirme başarısız."
                } finally {
                    part.delete()
                    conn?.disconnect()
                    busy.set(false)
                }
            a.runOnUiThread {
                if (!a.isFinishing && !a.isDestroyed) {
                    dialog.dismiss()
                    AlertDialog.Builder(a).setMessage(msg).setPositiveButton("Tamam", null).show()
                }
            }
        }
    }
}
