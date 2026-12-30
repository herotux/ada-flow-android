package app.adaflow

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.io.File
import kotlin.concurrent.thread

class TinyAsrCapture(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onFinished: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    private fun ui(block: () -> Unit) = main.post(block)

    fun start(language: String) {
        if (running) return
        val files = ModelManager.files(context)
        if (!files.ready) {
            onError("ابتدا مدل آفلاین را از صفحه اصلی نصب کن.")
            return
        }
        try {
            if (!TinyAsrNative.nativeInitialize(files.asr.absolutePath, files.vad.absolutePath, files.lid.absolutePath)) {
                onError("بارگذاری موتور TinyASR ناموفق بود.")
                return
            }
        } catch (e: Throwable) {
            onError("موتور TinyASR بارگذاری نشد: ${e.message ?: "خطای نامشخص"}")
            return
        }
        running = true
        ui { onStatus("آماده‌سازی میکروفون…") }
        worker = thread(name = "AdaFlow-TinyASR", priority = Thread.MAX_PRIORITY) {
            runRecognition(language)
        }
    }

    fun stop() {
        running = false
        try { recorder?.stop() } catch (_: Throwable) { }
        ui { onStatus("در حال نهایی‌سازی متن…") }
    }

    private fun runRecognition(preferredLanguage: String) {
        var session = 0L
        val parser = EventParser()
        var audio: AudioRecord? = null
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            audio = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, 8192)
            )
            if (audio.state != AudioRecord.STATE_INITIALIZED) error("میکروفون قابل راه‌اندازی نیست.")
            recorder = audio
            audio.startRecording()

            val shorts = ShortArray(CHUNK_SAMPLES)
            val preRoll = FloatArray(AUTO_DETECT_SAMPLES)
            var preCount = 0
            var selectedLanguage = when (preferredLanguage) {
                "fa" -> "fa"
                "en" -> "en"
                else -> ""
            }
            if (selectedLanguage.isNotEmpty()) {
                session = TinyAsrNative.nativeCreateSession(selectedLanguage)
                if (session == 0L) error("ساخت نشست تشخیص گفتار ناموفق بود.")
                ui { onStatus(if (selectedLanguage == "fa") "در حال شنیدن فارسی…" else "Listening in English…") }
            } else {
                ui { onStatus("در حال تشخیص زبان…") }
            }

            while (running) {
                val count = audio.read(shorts, 0, shorts.size, AudioRecord.READ_BLOCKING)
                if (count <= 0) continue
                val chunk = FloatArray(count) { index -> shorts[index] / 32768.0f }

                if (session == 0L) {
                    val copy = minOf(count, preRoll.size - preCount)
                    System.arraycopy(chunk, 0, preRoll, preCount, copy)
                    preCount += copy
                    if (preCount >= preRoll.size) {
                        selectedLanguage = TinyAsrNative.nativeDetectLanguage(preRoll)
                        if (selectedLanguage != "en" && selectedLanguage != "fa") selectedLanguage = "fa"
                        session = TinyAsrNative.nativeCreateSession(selectedLanguage)
                        if (session == 0L) error("ساخت نشست تشخیص گفتار ناموفق بود.")
                        ui { onStatus(if (selectedLanguage == "fa") "فارسی تشخیص داده شد؛ در حال شنیدن…" else "English detected; listening…") }
                        val events = TinyAsrNative.nativePush(session, preRoll)
                        parser.consume(events)
                        ui { onPartial(parser.text()) }
                    }
                } else {
                    val events = TinyAsrNative.nativePush(session, chunk)
                    parser.consume(events)
                    val current = parser.text()
                    if (current.isNotBlank()) ui { onPartial(current) }
                }
            }

            if (session == 0L && preCount > 0) {
                selectedLanguage = if (preferredLanguage == "en") "en" else "fa"
                session = TinyAsrNative.nativeCreateSession(selectedLanguage)
                if (session != 0L) {
                    val first = preRoll.copyOf(preCount)
                    parser.consume(TinyAsrNative.nativePush(session, first))
                }
            }
            if (session != 0L) {
                parser.consume(TinyAsrNative.nativeFinish(session))
                val finalText = parser.text().trim()
                ui {
                    if (finalText.isNotBlank()) onFinished(finalText)
                    else onStatus("گفتاری تشخیص داده نشد.")
                }
            } else {
                ui { onStatus("صدای کافی برای تشخیص دریافت نشد.") }
            }
        } catch (e: Throwable) {
            ui { onError(e.message ?: "خطا در ضبط یا تشخیص گفتار") }
        } finally {
            try { if (audio?.recordingState == AudioRecord.RECORDSTATE_RECORDING) audio.stop() } catch (_: Throwable) { }
            try { audio?.release() } catch (_: Throwable) { }
            recorder = null
            if (session != 0L) {
                try { TinyAsrNative.nativeFreeSession(session) } catch (_: Throwable) { }
            }
            running = false
        }
    }

    private class EventParser {
        private val committed = StringBuilder()
        private var partial = ""

        fun consume(json: String?) {
            if (json.isNullOrBlank()) return
            try {
                val events = JSONArray(json)
                for (i in 0 until events.length()) {
                    val event = events.optJSONObject(i) ?: continue
                    when (event.optString("type")) {
                        "commit" -> appendText(words(event.optJSONArray("words")))
                        "replace" -> {
                            committed.setLength(0)
                            appendText(words(event.optJSONArray("words")))
                            partial = ""
                        }
                        "partial" -> {
                            val open = words(event.optJSONArray("open"))
                            val tail = words(event.optJSONArray("tail"))
                            partial = listOf(open, tail).filter { it.isNotBlank() }.joinToString(" ")
                        }
                    }
                }
            } catch (_: Exception) { }
        }

        private fun words(array: JSONArray?): String {
            if (array == null) return ""
            val out = StringBuilder()
            for (i in 0 until array.length()) {
                val word = array.optJSONObject(i) ?: continue
                val value = word.optString("text")
                if (value.isBlank()) continue
                val join = word.optBoolean("join", false)
                if (out.isNotEmpty() && !join && !value.startsWith(" ") && !out.endsWith(" ")) out.append(' ')
                out.append(value)
            }
            return out.toString().trim()
        }

        private fun appendText(value: String) {
            if (value.isBlank()) return
            if (committed.isNotEmpty()) committed.append(' ')
            committed.append(value)
            partial = ""
        }

        fun text(): String = listOf(committed.toString(), partial).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 2_048
        private const val AUTO_DETECT_SAMPLES = 48_000
    }
}
