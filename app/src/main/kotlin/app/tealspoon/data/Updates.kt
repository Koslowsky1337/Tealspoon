package app.tealspoon.data

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.tealspoon.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Eine stabile Version auf GitHub. code ist die laufende Nummer am Ende, daran erkennt Android die neuere App. size 0: unbekannt. */
@Serializable
data class Update(val version: String, val code: Int, val news: List<String>, val url: String, val size: Long)

/** Sucht nach neuen Versionen. GitHub erfährt dabei nur, dass jemand nachsieht, keine Daten aus der App. */
open class Updates {
    open val installed: Int get() = BuildConfig.VERSION_CODE

    /** Die neueste stabile Version. Testversionen liefert GitHub unter dieser Adresse nicht. */
    open suspend fun latest(): Update = withContext(Dispatchers.IO) {
        val test = BuildConfig.APPLICATION_ID.endsWith(".test")
        // Die Webseite leitet auf die neueste Version weiter. Das reicht meistens schon und geht beliebig oft.
        val quick = runCatching { fromLink(newestLink(), test) }.getOrNull()
        if (quick != null && quick.code <= installed) return@withContext quick
        // Die Neuigkeiten stehen in der Schnittstelle. Sie erlaubt nur 60 Abfragen in der Stunde für alle, die sich eine Internetadresse teilen.
        val full = runCatching { details(test) }
        full.getOrNull() ?: quick ?: throw full.exceptionOrNull()!!
    }

    private fun newestLink(): String? {
        val c = connect("https://github.com/$REPO/releases/latest")
        c.instanceFollowRedirects = false
        c.requestMethod = "HEAD"
        return try { c.responseCode; c.getHeaderField("Location") } finally { c.disconnect() }
    }

    private fun details(test: Boolean): Update {
        val c = connect("https://api.github.com/repos/$REPO/releases/latest")
        try {
            if (c.responseCode != 200) throw IOException("GitHub antwortet mit ${c.responseCode}")
            return parse(c.inputStream.use { it.readBytes().decodeToString() }, test) ?: throw IOException("Keine passende App in der Antwort")
        } finally {
            c.disconnect()
        }
    }

    /**
     * Lädt die neue Version über den Browser. Selbst installieren darf die App bewusst nicht: Die Berechtigung dafür nutzt auch Schadsoftware,
     * und Google Play Protect warnt dann vor der App.
     */
    fun download(from: Context, u: Update): Boolean {
        val page = Intent(Intent.ACTION_VIEW, u.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        // Die GitHub-App würde Links zu GitHub sonst an sich ziehen. Für eine Adresse ohne Namen kommt nur ein Browser infrage.
        val browser = Intent(page).apply { selector = Intent(Intent.ACTION_VIEW, "https://".toUri()).addCategory(Intent.CATEGORY_BROWSABLE) }
        return runCatching { from.startActivity(browser) }.recoverCatching { from.startActivity(page) }.isSuccess
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Tealspoon/${BuildConfig.VERSION_NAME}")
    }

    @Serializable private data class Release(@SerialName("tag_name") val tag: String, val body: String? = null, val assets: List<Asset> = emptyList())
    @Serializable private data class Asset(val name: String, val size: Long, @SerialName("browser_download_url") val url: String)

    companion object {
        const val REPO = "Koslowsky1337/Tealspoon"
        const val FILES = "${BuildConfig.APPLICATION_ID}.files"
        private val json = Json { ignoreUnknownKeys = true }

        private fun file(test: Boolean) = if (test) "Tealspoon-Test.apk" else "Tealspoon.apk"

        /** Aus der Weiterleitung auf die neueste Version, zum Beispiel …/releases/tag/v1.1.40. Neuigkeiten und Größe fehlen dabei. */
        fun fromLink(link: String?, test: Boolean): Update? {
            val version = link?.removePrefix("https://github.com/$REPO/releases/tag/v")?.takeIf { it != link && Regex("\\d+\\.\\d+\\.\\d+").matches(it) } ?: return null
            val code = version.substringAfterLast('.').toIntOrNull() ?: return null
            return Update(version, code, emptyList(), "https://github.com/$REPO/releases/download/v$version/${file(test)}", 0)
        }

        /** Liest die Antwort von GitHub. test: Die Test-App aktualisiert sich nur mit der Test-App. */
        fun parse(text: String, test: Boolean): Update? {
            val r = runCatching { json.decodeFromString<Release>(text) }.getOrNull() ?: return null
            val a = r.assets.firstOrNull { it.name == file(test) } ?: return null
            if (!a.url.startsWith("https://github.com/$REPO/releases/download/")) return null
            val version = r.tag.removePrefix("v")
            val code = version.substringAfterLast('.').toIntOrNull() ?: return null
            val news = r.body.orEmpty().lines().map { it.trim() }.filter { it.startsWith("- ") }.map { it.drop(2).replace("**", "").trim() }
            return Update(version, code, news, a.url, a.size)
        }
    }
}
