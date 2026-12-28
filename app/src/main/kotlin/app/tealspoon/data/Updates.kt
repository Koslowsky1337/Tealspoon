package app.tealspoon.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import app.tealspoon.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Eine stabile Version auf GitHub. code ist die laufende Nummer am Ende, daran erkennt Android die neuere App. */
@Serializable
data class Update(val version: String, val code: Int, val news: List<String>, val url: String, val size: Long, val sha256: String? = null)

/** Sucht, lädt und installiert neue Versionen. GitHub erfährt dabei nur, dass jemand nachsieht, keine Daten aus der App. */
open class Updates(private val context: Context) {
    open val installed: Int get() = BuildConfig.VERSION_CODE

    /** Die neueste stabile Version. Testversionen liefert GitHub unter dieser Adresse nicht. */
    open suspend fun latest(): Update = withContext(Dispatchers.IO) {
        val c = connect("https://api.github.com/repos/$REPO/releases/latest")
        try {
            if (c.responseCode != 200) throw IOException("GitHub antwortet mit ${c.responseCode}")
            parse(c.inputStream.use { it.readBytes().decodeToString() }, BuildConfig.APPLICATION_ID.endsWith(".test")) ?: throw IOException("Keine passende App in der Antwort")
        } finally {
            c.disconnect()
        }
    }

    /** Lädt die App und prüft sie, bevor Android sie zu sehen bekommt. */
    open suspend fun download(u: Update, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        folder().apply { deleteRecursively(); mkdirs() }
        // Erst nach der Prüfung bekommt die Datei ihren richtigen Namen. Ein abgebrochener Rest gilt so nie als fertig.
        val file = File(folder(), "laden.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val c = connect(u.url)
        try {
            if (c.responseCode != 200) throw IOException("GitHub antwortet mit ${c.responseCode}")
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        onProgress((done / u.size.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val sum = digest.digest().joinToString("") { "%02x".format(it) }
        if (file.length() != u.size || u.sha256 != null && u.sha256 != sum) { file.delete(); throw IOException("Die Datei ist unvollständig") }
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
        @Suppress("DEPRECATION")
        val code = info?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
        if (info?.packageName != context.packageName || code == null || code <= installed) { file.delete(); throw IOException("Das ist keine neuere Tealspoon-App") }
        fileFor(u).also { file.renameTo(it) }
    }

    private fun folder() = File(context.cacheDir, "update")

    private fun fileFor(u: Update) = File(folder(), "Tealspoon-${u.version}.apk")

    /** Schon geladen? Beim Erlauben der Installation beendet Android die App manchmal, dann muss nichts noch einmal geladen werden. */
    open fun ready(u: Update): File? = fileFor(u).takeIf { it.exists() && it.length() == u.size }

    open fun clean() { folder().deleteRecursively() }

    /** Übergibt an Android. Dort bestätigt man die Installation, und Android vergleicht die Unterschrift mit der installierten App. */
    open fun install(from: Context, file: File) {
        val uri = FileProvider.getUriForFile(from, FILES, file)
        from.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Tealspoon/${BuildConfig.VERSION_NAME}")
    }

    @Serializable private data class Release(@SerialName("tag_name") val tag: String, val body: String? = null, val assets: List<Asset> = emptyList())
    @Serializable private data class Asset(val name: String, val size: Long, val digest: String? = null, @SerialName("browser_download_url") val url: String)

    companion object {
        const val REPO = "Koslowsky1337/Tealspoon"
        const val FILES = "${BuildConfig.APPLICATION_ID}.files"
        private val json = Json { ignoreUnknownKeys = true }

        /** Liest die Antwort von GitHub. test: Die Test-App aktualisiert sich nur mit der Test-App. */
        fun parse(text: String, test: Boolean): Update? {
            val r = runCatching { json.decodeFromString<Release>(text) }.getOrNull() ?: return null
            val a = r.assets.firstOrNull { it.name == if (test) "Tealspoon-Test.apk" else "Tealspoon.apk" } ?: return null
            if (!a.url.startsWith("https://github.com/$REPO/releases/download/")) return null
            val version = r.tag.removePrefix("v")
            val code = version.substringAfterLast('.').toIntOrNull() ?: return null
            val news = r.body.orEmpty().lines().map { it.trim() }.filter { it.startsWith("- ") }.map { it.drop(2).replace("**", "").trim() }
            return Update(version, code, news, a.url, a.size, a.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"))
        }
    }
}
