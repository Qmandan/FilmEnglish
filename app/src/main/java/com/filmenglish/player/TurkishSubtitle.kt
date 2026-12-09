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
            val target=file(context,uri)
            val checkpoint=File(target.path+".checkpoint")
            val hash=java.security.MessageDigest.getInstance("SHA-256").digest(AiSrt.encode(cues).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
            val saved=runCatching{AtomicFile(checkpoint).openRead().bufferedReader().use{it.readText()}}.getOrDefault("")
            val previous=if(saved.substringBefore('\n')==hash)AiSrt.parse(saved.substringAfter('\n',"")) else emptyList()
            val result=ArrayList<MainActivity.Cue>()
            if(previous.size<=cues.size&&previous.indices.all{previous[it].start==cues[it].start&&previous[it].end==cues[it].end})result.addAll(previous)
            progress(result.size,cues.size)
            for (cue in cues.drop(result.size)) {
                if(cancelled()) throw CancellationException()
                val translated = Tasks.await(client.translate(cue.text), 60, TimeUnit.SECONDS)
                check(translated.isNotBlank()) { "Boş çeviri: ${result.size+1}" }
                result.add(cue.copy(text=translated))
                AiSrt.write(checkpoint,hash+"\n"+AiSrt.encode(result))
                progress(result.size,cues.size)
            }
            if(cancelled()) throw CancellationException()
            AiSrt.write(target,AiSrt.encode(result));checkpoint.delete()
            return result
        } finally { client.close() }
    }
}
