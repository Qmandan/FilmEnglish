package com.filmenglish.player

object WhisperBridge {
    init {
        System.loadLibrary("filmenglish_whisper")
    }

    external fun nativeTranscribe(path: String, pcm: ShortArray, threads: Int): ByteArray

    external fun nativeOpen(path: String): Long

    external fun nativeRun(handle: Long, pcm: ShortArray, threads: Int): ByteArray

    external fun nativeFast(handle: Long, pcm: ShortArray, threads: Int): ByteArray

    external fun nativeClose(handle: Long)

    external fun nativeSystemInfo(): String
}
