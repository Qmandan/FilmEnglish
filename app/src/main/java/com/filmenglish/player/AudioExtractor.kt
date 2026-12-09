package com.filmenglish.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import java.util.concurrent.CancellationException

object AudioExtractor {
    data class Result(val samples: Long, val language: String, val durationUs: Long)
    data class AudioTrack(val index: Int, val language: String, val mime: String, val channels: Int) {
        val english get() = language == "eng" || language == "en" || language.startsWith("en-") || language.startsWith("en_")
        val unknown get() = language in listOf("und", "", "unknown")
        fun label() = "Ses kanalı ${index + 1} • ${if(english) "İngilizce" else if(language in listOf("tr","tur","tr-tr")) "Türkçe" else if(unknown) "Dil belirtilmemiş" else language} • $mime • $channels kanal"
    }
    fun audioTracks(context: Context, uri: Uri): List<AudioTrack> {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            return (0 until ex.trackCount).mapNotNull { i ->
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if(!mime.startsWith("audio/")) null else AudioTrack(i, f.getString(MediaFormat.KEY_LANGUAGE)?.trim()?.lowercase(java.util.Locale.ROOT) ?: "und", mime, if(f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0)
            }
        } finally { ex.release() }
    }
    // Streams bounded PCM blocks; timestamps are the source media timestamps.
    fun decode(context: Context, uri: Uri, limitUs: Long = Long.MAX_VALUE,
               cancelled: () -> Boolean, trackIndex: Int? = null, consume: (Long, ShortArray) -> Unit): Result {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(context, uri, null)
            val tracks = (0 until ex.trackCount).filter { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            require(tracks.isNotEmpty()) { "Ses kanalı bulunamadı" }
            fun language(i: Int) = ex.getTrackFormat(i).getString(MediaFormat.KEY_LANGUAGE)?.lowercase() ?: "und"
            val index = trackIndex?.also { require(it in tracks) { "Seçilen ses kanalı bulunamadı" } } ?: tracks.firstOrNull { language(it) in listOf("en", "eng", "en-us", "en-gb") }
                ?: tracks.singleOrNull()?.takeIf { language(it) == "und" }
                ?: error("İngilizce ses kanalı etiketlenmemiş; otomatik seçim güvenli değil")
            val format = ex.getTrackFormat(index)
            ex.selectTrack(index)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var phase = 0L
            var sum = 0.0
            var count = 0
            var total = 0L
            var firstTime = Long.MIN_VALUE
            var packets = 0L
            var decodedBytes = 0L
            var lastProgress = android.os.SystemClock.elapsedRealtime()
            var end = false
            var done = false
            val info = MediaCodec.BufferInfo()
            while (!done) {
                if (cancelled()) throw CancellationException()
                check(android.os.SystemClock.elapsedRealtime() - lastProgress < 120000) { "Ses çözücü zaman aşımı (paket: $packets, PCM bayt: $decodedBytes)" }
                if (!end) {
                    val input = decoder.dequeueInputBuffer(10000)
                    if (input >= 0) {
                        val buffer = decoder.getInputBuffer(input)!!
                        buffer.clear()
                        val time = ex.sampleTime
                        if (firstTime == Long.MIN_VALUE && time != -1L) firstTime = time
                        val relative = if (firstTime == Long.MIN_VALUE) 0L else (time - firstTime).coerceAtLeast(0L)
                        val n = if (time == -1L || relative >= limitUs) -1 else ex.readSampleData(buffer, 0)
                        if (n < 0) { decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); end = true }
                        else { decoder.queueInputBuffer(input, 0, n, time.coerceAtLeast(0L), 0); packets++; ex.advance(); lastProgress = android.os.SystemClock.elapsedRealtime() }
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 10000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = decoder.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    require(!f.containsKey("pcm-encoding") || f.getInteger("pcm-encoding") == 2) { "PCM16 dışındaki ses biçimi desteklenmiyor" }
                    require(rate >= 16000 && channels > 0) { "Desteklenmeyen ses biçimi" }
                    phase = 0; sum = 0.0; count = 0
                } else if (output >= 0) {
                    try {
                        done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        lastProgress = android.os.SystemClock.elapsedRealtime()
                        if (info.size == 0 || info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) continue
                        decodedBytes += info.size
                        val b = decoder.getOutputBuffer(output)!!
                        b.position(info.offset); b.limit(info.offset + info.size)
                        val pcm = b.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frames = pcm.remaining() / channels
                        val out = ShortArray((frames.toLong() * 16000 / rate + 2).toInt())
                        var used = 0
                        repeat(frames) {
                            var mono = 0.0
                            repeat(channels) { mono += pcm.get().toDouble() }
                            sum += mono / channels; count++
                            phase += 16000
                            if (phase >= rate) { out[used++] = (sum / count).toInt().coerceIn(-32768,32767).toShort(); phase -= rate; sum = 0.0; count = 0 }
                        }
                        if (used > 0) { consume(info.presentationTimeUs, out.copyOf(used)); total += used }
                        done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally {
                        decoder.releaseOutputBuffer(output, false)
                        // Whisper inference in consume() is not decoder inactivity.
                        lastProgress = android.os.SystemClock.elapsedRealtime()
                    }
                }
            }
            check(total > 0) { "Ses verisi alınamadı. Codec: ${format.getString(MediaFormat.KEY_MIME)}, paket: $packets, PCM bayt: $decodedBytes, ilk zaman: $firstTime µs" }
            return Result(total, language(index), total * 1000000 / 16000)
        } finally { try { codec?.stop() } catch (_: Exception) {} ; codec?.release(); ex.release() }
    }
}
