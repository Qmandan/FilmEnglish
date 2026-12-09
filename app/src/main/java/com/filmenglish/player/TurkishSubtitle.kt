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
            while(result.size<cues.size) {
                if(cancelled()) throw CancellationException()
                AiProtection.awaitSafe(context,cancelled,80+result.size*20/cues.size)
                val group=mutableListOf(cues[result.size])
                while(group.size<3 && result.size+group.size<cues.size) {
                    val last=group.last(); val next=cues[result.size+group.size]
                    if(last.text.trim().lastOrNull() in listOf('.', '!', '?') || next.start-last.end !in 0L..700L || next.end-group.first().start>12000L) break
                    group.add(next)
                }
                fun translate(text:String)=Tasks.await(client.translate(text),60,TimeUnit.SECONDS)
                val separator=" ||| "
                val parts=if(group.size>1) translate(group.joinToString(separator){it.text}).split("|||").map{it.trim()} else emptyList()
                val translations=if(parts.size==group.size && parts.all{it.isNotBlank()}) parts else group.map{translate(it.text)}
                check(translations.all{it.isNotBlank()}) { "Boş çeviri: ${result.size+1}" }
                if(cancelled()) throw CancellationException()
                group.zip(translations).forEach{(cue,translated)->result.add(cue.copy(text=translated))}
                AiSrt.write(checkpoint,hash+"\n"+AiSrt.encode(result))
                progress(result.size,cues.size)
            }
            if(cancelled()) throw CancellationException()
            AiSrt.write(target,AiSrt.encode(result));checkpoint.delete()
            return result
        } finally { client.close() }
    }
}
