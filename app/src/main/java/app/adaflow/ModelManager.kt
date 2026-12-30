package app.adaflow

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

object ModelManager {
    data class Files(val asr: File, val vad: File, val lid: File) {
        val ready: Boolean get() = asr.length() > 10_000_000 && vad.length() > 500_000 && lid.length() > 500_000
    }

    fun files(context: Context): Files {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        return Files(File(dir, "en-fa.tzf"), File(dir, "silero_vad.onnx"), File(dir, "tinylid.bin"))
    }

    fun isInstalled(context: Context) = files(context).ready

    suspend fun install(context: Context, onProgress: (String) -> Unit) = withContext(Dispatchers.IO) {
        val target = files(context)
        downloadGzip("https://raw.githubusercontent.com/dkaraush/tinyasr/main/models/en-fa.tzf.gz", target.asr, "مدل فارسی و انگلیسی", onProgress)
        downloadGzip("https://raw.githubusercontent.com/dkaraush/tinyasr/main/models/silero_vad.onnx.gz", target.vad, "تشخیص سکوت", onProgress)
        downloadGzip("https://raw.githubusercontent.com/dkaraush/tinyasr/main/models/tinylid.bin.gz", target.lid, "تشخیص زبان", onProgress)
        require(target.ready) { "فایل‌های مدل ناقص هستند." }
        val header = target.asr.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        require(String(header, Charsets.US_ASCII).startsWith("TZF")) { "ساختار مدل TinyASR معتبر نیست." }
        onProgress("مدل آفلاین آماده است")
    }

    private fun downloadGzip(url: String, output: File, label: String, onProgress: (String) -> Unit) {
        if (output.exists() && output.length() > 500_000) return
        val compressed = File(output.parentFile, output.name + ".download")
        val partial = File(output.parentFile, output.name + ".part")
        try {
            onProgress("دریافت $label…")
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AdaFlow-Android")
            }
            connection.connect()
            require(connection.responseCode in 200..299) { "دریافت $label ناموفق بود: HTTP ${connection.responseCode}" }
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(compressed).use { outputStream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        outputStream.write(buffer, 0, count)
                    }
                    outputStream.fd.sync()
                }
            }
            connection.disconnect()
            onProgress("آماده‌سازی $label…")
            GZIPInputStream(BufferedInputStream(compressed.inputStream())).use { input ->
                BufferedOutputStream(FileOutputStream(partial)).use { outputStream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        outputStream.write(buffer, 0, count)
                    }
                }
            }
            require(partial.length() > 500_000) { "فایل $label ناقص است." }
            if (output.exists()) output.delete()
            check(partial.renameTo(output)) { "ذخیره $label ناموفق بود." }
        } finally {
            compressed.delete()
            partial.delete()
        }
    }
}
