package com.filmenglish.player

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CancellationException

object FullSubtitle {
    private const val BLOCK = 480000
    private fun key(uri: Uri) = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun file(context: Context, uri: Uri) = File(File(context.filesDir,"ai_subtitles"), key(uri)+".en.srt")
    private fun stamp(ms: Long): String = String.format(Locale.US,"%02d:%02d:%02d,%03d",ms/3600000,ms/60000%60,ms/1000%60,ms%1000)
    private fun write(file: File, value: String) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try { out.write(value.toByteArray(Charsets.UTF_8)); atomic.finishWrite(out) }
        catch (e: Exception) { atomic.failWrite(out); throw e }
    }
    fun run(context: Context, uri: Uri, model: File, duration: Long, cancelled: () -> Boolean, trackIndex: Int? = null, progress: (Long,Int)->Unit): File {
        val target = file(context,uri)
        val partial = File(target.path+".partial")
        val checkpoint = File(target.path+".checkpoint")
        val channelFile = File(target.path+".audio-track")
        val previous = if(channelFile.isFile) channelFile.readText().toIntOrNull() else null
        if(trackIndex != null) {
            // Old checkpoints have no channel identity: restart rather than mix languages.
            if(previous != trackIndex) {
                for(f in listOf(partial,checkpoint)) for(suffix in listOf("", ".bak", ".new")) File(f.path+suffix).delete()
            }
            write(channelFile,trackIndex.toString())
        }
        // Checkpoint contains the processed block count and SRT in one atomic transaction.
        val saved = if(checkpoint.exists()) AtomicFile(checkpoint).openRead().bufferedReader().use { it.readText() } else ""
        val skip = saved.substringBefore('\n').toIntOrNull() ?: 0
        val srt = StringBuilder(if(skip>0) saved.substringAfter('\n',"") else "")
        var number = Regex("(?m)^\\d+\\r?$").findAll(srt).count()
        var blockIndex=0; var used=0; var startUs=0L
        val pcm=ShortArray(BLOCK)
        val pattern=Regex("(?m)^(\\d+) --> (\\d+) ms\\r?\\n")
        var handle = 0L
        fun flush() {
            if(used==0)return
            if(cancelled())throw CancellationException()
            blockIndex++
            val endMs=startUs/1000+used*1000L/16000
            if(blockIndex>skip) {
                if(handle==0L) { handle=WhisperBridge.nativeOpen(model.absolutePath); check(handle!=0L){"Whisper modeli açılamadı"} }
                val raw=WhisperBridge.nativeRun(handle,pcm.copyOf(used),4).toString(Charsets.UTF_8)
                val matches=pattern.findAll(raw).toList()
                for((i,m) in matches.withIndex()) {
                    val a=(startUs/1000+m.groupValues[1].toLong()).coerceIn(startUs/1000,endMs)
                    val b=(startUs/1000+m.groupValues[2].toLong()).coerceIn(a,endMs)
                    val text=raw.substring(m.range.last+1,matches.getOrNull(i+1)?.range?.first ?: raw.length).trim()
                    if(b>a && text.isNotBlank()) { number++; srt.append(number).append('\n').append(stamp(a)).append(" --> ").append(stamp(b)).append('\n').append(text).append("\n\n") }
                }
                write(checkpoint,"$blockIndex\n$srt")
                write(partial,srt.toString())
            }
            used=0; progress(endMs,number)
            if(cancelled())throw CancellationException()
        }
        try {
        AudioExtractor.decode(context,uri,Long.MAX_VALUE,cancelled,trackIndex) { timestamp, data ->
            var offset=0
            // A real timestamp discontinuity starts a fresh block rather than shifting later cues.
            if(used>0 && kotlin.math.abs(timestamp-(startUs+used*1000000L/16000))>250000) flush()
            while(offset<data.size) {
                if(used==0)startUs=(timestamp+offset*1000000L/16000).coerceAtLeast(0)
                val n=minOf(BLOCK-used,data.size-offset)
                data.copyInto(pcm,used,offset,offset+n); used+=n; offset+=n
                if(used==BLOCK)flush()
            }
        }
        flush()
        check(number>0){"Konuşma bulunamadı"}
        write(target,srt.toString()); checkpoint.delete(); partial.delete()
        return target
        } finally {
            if(handle!=0L) WhisperBridge.nativeClose(handle)
        }
    }
}
