package com.filmenglish.player

import android.app.Activity
import android.app.AlertDialog
import android.widget.ProgressBar
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object ModelDownloader {
    private const val NAME = "ggml-small.en-q5_1.bin"
    private const val URL_STRING = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.en-q5_1.bin"
    private val busy = AtomicBoolean(false)
    fun modelFile(activity: Activity) = File(File(activity.filesDir, "models"), NAME)
    private fun valid(file: File): Boolean = try {
        file.length() in 180_000_000L..210_000_000L && RandomAccessFile(file,"r").use { it.readInt() == 0x6c6d6767 }
    } catch (_: Exception) { false }
    fun show(activity: Activity) {
        val target = modelFile(activity)
        if (valid(target)) {
            AlertDialog.Builder(activity).setTitle("Whisper Small.en").setMessage("Model hazır. Çevrimdışı İngilizce altyazı oluşturabilirsiniz.").setPositiveButton("Tamam",null).show(); return
        }
        if (busy.get()) { AlertDialog.Builder(activity).setMessage("Model zaten indiriliyor.").setPositiveButton("Tamam",null).show(); return }
        AlertDialog.Builder(activity).setTitle("AI altyazı modeli").setMessage("Whisper Small.en Q5_1 (~190 MB). Wi-Fi önerilir. Model bir kez indirilir.").setNegativeButton("Vazgeç",null).setPositiveButton("İndir") { _, _ -> download(activity,target) }.show()
    }
    private fun download(activity: Activity,target: File) {
        if (!busy.compareAndSet(false,true)) return
        val cancelled = AtomicBoolean(false)
        val label = TextView(activity).apply { text = "Bağlanıyor…" }
        val bar = ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply { max=100; isIndeterminate=true }
        val layout = LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL; setPadding(40,24,40,24); addView(label); addView(bar) }
        val dialog = AlertDialog.Builder(activity).setTitle("Model indiriliyor").setView(layout).setCancelable(false).setNegativeButton("İptal",null).create()
        dialog.show(); dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { cancelled.set(true); label.text="İptal ediliyor…"; it.isEnabled=false }
        thread {
            val partial = File(target.parentFile, NAME+".part")
            var connection: HttpURLConnection? = null
            var message = "Model hazır."
            try {
                target.parentFile?.mkdirs()
                if (target.parentFile!!.usableSpace < 220_000_000L) error("Yeterli boş alan yok.")
                val conn = URL(URL_STRING).openConnection() as HttpURLConnection
                connection=conn; conn.connectTimeout=20000; conn.readTimeout=20000; conn.instanceFollowRedirects=true
                if(conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                val total=conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                var count=0L; var last=-1
                conn.inputStream.use { input -> partial.outputStream().use { output ->
                    val buffer=ByteArray(65536)
                    while(true) {
                        if(cancelled.get()) error("İndirme iptal edildi.")
                        val n=input.read(buffer); if(n<0) break
                        output.write(buffer,0,n); count+=n
                        if(count>210_000_000L) error("Beklenmeyen dosya boyutu.")
                        val percent=if(total>0) (count*100/total).toInt().coerceIn(0,100) else (count/1_000_000).toInt()
                        if(percent!=last) { last=percent; val mb=count/1_000_000; activity.runOnUiThread { if(!activity.isDestroyed) { bar.isIndeterminate=total<=0; if(total>0) bar.progress=percent; label.text=if(total>0) "%$percent • $mb MB" else "$mb MB" } } }
                    }
                } }
                if(cancelled.get()) error("İndirme iptal edildi.")
                if((total>0 && count!=total)||!valid(partial)) error("Model dosyası eksik veya geçersiz.")
                if(target.exists()&&!target.delete()) error("Eski model silinemedi.")
                if(!partial.renameTo(target)) error("Model kaydedilemedi.")
            } catch(e: Exception) { message=e.message ?: "İndirme başarısız." }
            finally { connection?.disconnect(); partial.delete(); busy.set(false) }
            activity.runOnUiThread { if(!activity.isFinishing&&!activity.isDestroyed) { dialog.dismiss(); AlertDialog.Builder(activity).setTitle("AI altyazı modeli").setMessage(message).setPositiveButton("Tamam",null).show() } }
        }
    }
}
