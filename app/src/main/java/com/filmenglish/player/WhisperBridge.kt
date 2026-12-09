package com.filmenglish.player

object WhisperBridge {
    init { System.loadLibrary("filmenglish_whisper") }
    external fun nativeSystemInfo(): String
}
