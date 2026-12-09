package com.filmenglish.player

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.translate.*
import com.google.mlkit.common.model.DownloadConditions
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.CancellationException

object TurkishSubtitle {
    fun file(context: Context, uri: Uri) = File(FullSubtitle.file(context,uri).path.removeSuffix(".en.srt")+".tr.srt")
    fun run(context: Context, uri: Uri, cues: List<MainActivity.Cue>, cancelled: () -> Boolean, progress: (Int,Int)->Unit): List<MainActivity.Cue> {
        require(cues.isNotEmpty()) { "İngilizce altyazı bulunamadı" }
        val client = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.TURKISH).build())
        try {
            Tasks.await(client.downloadModelIfNeeded(DownloadConditions.Builder().build()), 15, TimeUnit.MINUTES)
            val result = ArrayList<MainActivity.Cue>()
            for (cue in cues) {
                if(cancelled()) throw CancellationException()
                val translated = Tasks.await(client.translate(cue.text), 60, TimeUnit.SECONDS)
                check(translated.isNotBlank()) { "Boş çeviri: ${result.size+1}" }
                result.add(cue.copy(text=translated))
                progress(result.size,cues.size)
            }
            if(cancelled()) throw CancellationException()
            fun stamp(ms:Long) = String.format(java.util.Locale.US,"%02d:%02d:%02d,%03d",ms/3600000,ms/60000%60,ms/1000%60,ms%1000)
            val target=file(context,uri); target.parentFile?.mkdirs()
            val atomic=AtomicFile(target); val out=atomic.startWrite()
            try {
                out.write(result.mapIndexed { i,c -> "${i+1}\n${stamp(c.start)} --> ${stamp(c.end)}\n${c.text}\n\n" }.joinToString("").toByteArray(Charsets.UTF_8)); atomic.finishWrite(out)
            } catch(e:Exception) { atomic.failWrite(out); throw e }
            return result
        } finally { client.close() }
    }
}
