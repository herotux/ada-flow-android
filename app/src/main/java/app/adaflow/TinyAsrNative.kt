package app.adaflow

object TinyAsrNative {
    init { System.loadLibrary("adaflow") }

    external fun nativeInitialize(modelPath: String, vadPath: String, lidPath: String): Boolean
    external fun nativeGetLastError(): String
    external fun nativeDetectLanguage(samples: FloatArray): String
    external fun nativeCreateSession(language: String): Long
    external fun nativePush(session: Long, samples: FloatArray): String
    external fun nativeFinish(session: Long): String
    external fun nativeFreeSession(session: Long)
    external fun nativeRelease()
}
