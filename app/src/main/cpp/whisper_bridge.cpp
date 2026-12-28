#include <jni.h>
#include "whisper.h"
extern "C" JNIEXPORT jstring JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeSystemInfo(JNIEnv* env, jobject) {
    return env->NewStringUTF(whisper_print_system_info());
}

#include <algorithm>
#include <memory>
#include <sstream>
#include <vector>
static jbyteArray transcribe(JNIEnv* env, whisper_context* ctx, jshortArray pcm, jint threads, bool fast = false) {
    auto fail = [&](const char* message) -> jbyteArray {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message); return nullptr;
    };
    try {
        if (!ctx) return fail("Whisper session is closed");
        const jsize n = env->GetArrayLength(pcm);
        if (n <= 0 || n > 500000) return fail("Invalid test audio length");
        std::vector<jshort> input(n); env->GetShortArrayRegion(pcm, 0, n, input.data());
        if (env->ExceptionCheck()) return nullptr;
        std::vector<float> audio(n);
        for (int i=0;i<n;++i) audio[i]=input[i]/32768.0f;
        auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        params.language = "en"; params.translate = false; params.no_context = true; params.n_threads = std::max(1, std::min(4, (int)threads));
        // Small.en retains the original fallback strategy. Faster profiles use
        // one greedy decode instead of retrying uncertain segments at hotter temperatures.
        if (fast) { params.temperature_inc = 0.0f; params.greedy.best_of = 1; }
        params.print_progress = false; params.print_realtime = false; params.print_timestamps = false; params.print_special = false;
        if (whisper_full(ctx, params, audio.data(), n) != 0) return fail("Whisper transcription failed");
        std::ostringstream result;
        for (int i=0;i<whisper_full_n_segments(ctx);++i) {
            result << whisper_full_get_segment_t0(ctx,i)*10 << " --> " << whisper_full_get_segment_t1(ctx,i)*10 << " ms\n" << whisper_full_get_segment_text(ctx,i) << "\n\n";
        }
        auto s=result.str(); auto bytes=env->NewByteArray((jsize)s.size());
        if(bytes) env->SetByteArrayRegion(bytes,0,(jsize)s.size(),reinterpret_cast<const jbyte*>(s.data()));
        return bytes;
    } catch (...) { return fail("Native Whisper error"); }
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeTranscribe(JNIEnv* env, jobject, jstring path, jshortArray pcm, jint threads) {
    auto fail = [&](const char* message) -> jbyteArray {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message); return nullptr;
    };
    try {
        const char* raw = env->GetStringUTFChars(path, nullptr);
        if (!raw) return nullptr;
        std::string model(raw); env->ReleaseStringUTFChars(path, raw);
        auto cp = whisper_context_default_params(); cp.use_gpu = false;
        std::unique_ptr<whisper_context, decltype(&whisper_free)> ctx(whisper_init_from_file_with_params(model.c_str(), cp), whisper_free);
        if (!ctx) return fail("Whisper model could not be loaded");
        return transcribe(env, ctx.get(), pcm, threads);
    } catch (...) { return fail("Native Whisper error"); }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeOpen(JNIEnv* env, jobject, jstring path) {
    const char* raw = env->GetStringUTFChars(path, nullptr);
    if (!raw) return 0;
    whisper_context* ctx = nullptr;
    try {
        auto cp = whisper_context_default_params(); cp.use_gpu = false;
        ctx = whisper_init_from_file_with_params(raw, cp);
    } catch (...) {}
    env->ReleaseStringUTFChars(path, raw);
    if (!ctx) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "Whisper model could not be loaded");
    return reinterpret_cast<jlong>(ctx);
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeRun(JNIEnv* env, jobject, jlong handle, jshortArray pcm, jint threads) {
    return transcribe(env, reinterpret_cast<whisper_context*>(handle), pcm, threads);
}
extern "C" JNIEXPORT void JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeClose(JNIEnv*, jobject, jlong handle) {
    if (handle) whisper_free(reinterpret_cast<whisper_context*>(handle));
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_filmenglish_player_WhisperBridge_nativeFast(JNIEnv* env, jobject, jlong handle, jshortArray pcm, jint threads) {
    return transcribe(env, reinterpret_cast<whisper_context*>(handle), pcm, threads, true);
}
