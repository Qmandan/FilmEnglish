package com.filmenglish.player

object WhisperBridge {
    init { System.loadLibrary("filmenglish_whisper") }
    external fun nativeTranscribe(path: String, pcm: ShortArray, threads: Int): ByteArray
    external fun nativeSystemInfo(): String
}
