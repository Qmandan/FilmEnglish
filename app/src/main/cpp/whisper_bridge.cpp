#include <jni.h>
#include "whisper.h"
extern "C" JNIEXPORT jstring JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeSystemInfo(JNIEnv* env, jobject) {
    return env->NewStringUTF(whisper_print_system_info());
}
