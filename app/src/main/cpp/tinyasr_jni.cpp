#include <jni.h>
#include <android/log.h>
#include <fstream>
#include <iterator>
#include <mutex>
#include <string>
#include <vector>
#include "tinyasr.h"
#include "tinylid.h"

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "AdaFlowTinyASR", __VA_ARGS__)

static tinyasr_models* g_models = nullptr;
static TinylidModel* g_lid = nullptr;
static std::mutex g_mutex;
static std::string g_last_error = "موتور هنوز راه‌اندازی نشده است.";

static std::string toString(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string result = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}

static std::vector<uint8_t> readBytes(const std::string& path) {
    std::ifstream file(path, std::ios::binary);
    if (!file) return {};
    return std::vector<uint8_t>(std::istreambuf_iterator<char>(file), std::istreambuf_iterator<char>());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_app_adaflow_TinyAsrNative_nativeInitialize(JNIEnv* env, jobject, jstring modelPath, jstring vadPath, jstring lidPath) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_models && g_lid) return JNI_TRUE;
    g_last_error.clear();

    const std::string model = toString(env, modelPath);
    const std::string vad = toString(env, vadPath);
    const std::string lid = toString(env, lidPath);
    char error[512] = {0};

    g_models = tinyasr_load_file(model.c_str(), vad.c_str(), error, sizeof(error));
    if (!g_models) {
        g_last_error = std::string("بارگذاری فایل مدل ASR ناموفق بود: ") + (error[0] ? error : "علت نامشخص");
        LOGE("%s", g_last_error.c_str());
        return JNI_FALSE;
    }
    const auto lidBytes = readBytes(lid);
    const auto vadBytes = readBytes(vad);
    if (lidBytes.empty() || vadBytes.empty()) {
        g_last_error = "فایل مدل تشخیص زبان یا VAD قابل خواندن نیست.";
        LOGE("%s", g_last_error.c_str());
        tinyasr_free(g_models); g_models = nullptr;
        return JNI_FALSE;
    }
    g_lid = tinylid_load(lidBytes.data(), lidBytes.size());
    if (!g_lid || tinylid_set_vad(g_lid, vadBytes.data(), vadBytes.size()) != 0) {
        g_last_error = "راه‌اندازی مدل تشخیص زبان یا VAD ناموفق بود.";
        LOGE("%s", g_last_error.c_str());
        if (g_lid) tinylid_free(g_lid);
        g_lid = nullptr;
        tinyasr_free(g_models); g_models = nullptr;
        return JNI_FALSE;
    }
    tinyasr_set_threads(g_models, 2);
    tinylid_set_threads(g_lid, 2);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_adaflow_TinyAsrNative_nativeGetLastError(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return env->NewStringUTF(g_last_error.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_adaflow_TinyAsrNative_nativeDetectLanguage(JNIEnv* env, jobject, jfloatArray audio) {
    if (!g_lid || !audio) return env->NewStringUTF("fa");
    const jsize count = env->GetArrayLength(audio);
    jfloat* samples = env->GetFloatArrayElements(audio, nullptr);
    char language[32] = {0};
    float probability = 0.0f;
    const int result = tinylid_detect(g_lid, samples, static_cast<size_t>(count), "en,fa", language, sizeof(language), &probability);
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    if (result != 1 || (std::string(language) != "fa" && std::string(language) != "en")) return env->NewStringUTF("fa");
    return env->NewStringUTF(language);
}

extern "C" JNIEXPORT jlong JNICALL
Java_app_adaflow_TinyAsrNative_nativeCreateSession(JNIEnv* env, jobject, jstring language) {
    if (!g_models) return 0;
    const std::string lang = toString(env, language);
    char error[512] = {0};
    auto* session = tinyasr_session_new(g_models, lang.c_str(), nullptr, 4, 0, error, sizeof(error));
    if (!session) LOGE("tinyasr_session_new failed: %s", error);
    return reinterpret_cast<jlong>(session);
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_adaflow_TinyAsrNative_nativePush(JNIEnv* env, jobject, jlong handle, jfloatArray audio) {
    auto* session = reinterpret_cast<tinyasr_session*>(handle);
    if (!session || !audio) return env->NewStringUTF("[]");
    const jsize count = env->GetArrayLength(audio);
    jfloat* samples = env->GetFloatArrayElements(audio, nullptr);
    const char* result = tinyasr_session_push(session, samples, static_cast<size_t>(count));
    jstring output = env->NewStringUTF(result ? result : "[]");
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    return output;
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_adaflow_TinyAsrNative_nativeFinish(JNIEnv* env, jobject, jlong handle) {
    auto* session = reinterpret_cast<tinyasr_session*>(handle);
    if (!session) return env->NewStringUTF("[]");
    const char* result = tinyasr_session_finish(session);
    return env->NewStringUTF(result ? result : "[]");
}

extern "C" JNIEXPORT void JNICALL
Java_app_adaflow_TinyAsrNative_nativeFreeSession(JNIEnv*, jobject, jlong handle) {
    auto* session = reinterpret_cast<tinyasr_session*>(handle);
    if (session) tinyasr_session_free(session);
}

extern "C" JNIEXPORT void JNICALL
Java_app_adaflow_TinyAsrNative_nativeRelease(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_lid) { tinylid_free(g_lid); g_lid = nullptr; }
    if (g_models) { tinyasr_free(g_models); g_models = nullptr; }
}
