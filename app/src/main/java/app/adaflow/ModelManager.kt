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
    private const val UPSTREAM = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"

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
        downloadGzip("models/en-fa.tzf.gz", "7e05ada18689b74815f301c02157c898bbd855a5", target.asr, "مدل فارسی و انگلیسی", onProgress)
        downloadGzip("models/silero_vad.onnx.gz", "a7c248644718ed29544de783889463a292995045", target.vad, "تشخیص سکوت", onProgress)
        downloadGzip("models/tinylid.bin.gz", "80dfd7679551ab9c2e8e4319e77810aeadea3dd8", target.lid, "تشخیص زبان", onProgress)
        require(target.ready) { "فایل‌های مدل ناقص هستند." }
        val header = target.asr.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        require(String(header, Charsets.US_ASCII).startsWith("TZF")) { "ساختار مدل TinyASR معتبر نیست." }
        onProgress("مدل آفلاین آماده است")
    }

    private fun downloadGzip(path: String, expectedGitBlobSha: String, output: File, label: String, onProgress: (String) -> Unit) {
        if (output.exists() && output.length() > 500_000) return
        val url = "https://raw.githubusercontent.com/dkaraush/tinyasr/$UPSTREAM/$path"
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
            require(gitBlobSha1(compressed) == expectedGitBlobSha) { "اعتبارسنجی فایل $label ناموفق بود." }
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

    private fun gitBlobSha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8))
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
