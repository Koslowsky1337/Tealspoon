package app.tealspoon.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tealspoon.DebugTools
import app.tealspoon.TealspoonApp
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Schreibt das Backup von selbst in eine Datei, die der Nutzer einmal ausgesucht hat, zum Beispiel in Google Drive.
 * Das läuft über die Dateiauswahl von Android. Die App braucht dafür kein Konto und sieht nichts anderes in der Cloud.
 */
class AutoBackup(private val context: Context, private val repo: Repo) {
    private val prefs = repo.prefs
    private val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** Merkt sich das Ziel und schreibt gleich das erste Backup. Klappt das nicht, bleibt alles aus. */
    suspend fun start(uri: Uri): Boolean {
        val old = prefs.backupUri
        val kept = uri.scheme != "content" || runCatching {
            context.contentResolver.takePersistableUriPermission(uri, access)
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        }.getOrDefault(false)
        if (!kept || !write(uri, force = true)) return false
        if (old != null && old != uri.toString()) release(Uri.parse(old))
        prefs.backupUri = uri.toString()
        prefs.backupHiddenUntil = 0
        repo.count(Counter.BACKUPS)
        return true
    }

    fun stop() {
        prefs.backupUri?.let { release(Uri.parse(it)) }
        prefs.backupUri = null
        prefs.backupHash = null
        prefs.backupFailedAt = 0
    }

    private fun release(uri: Uri) = runCatching { context.contentResolver.releasePersistableUriPermission(uri, access) }

    /** Sichert, wenn sich seit dem letzten Mal etwas geändert hat. force: auf jeden Fall. */
    suspend fun run(force: Boolean = false): Boolean = prefs.backupUri?.let { write(Uri.parse(it), force) } ?: true

    private suspend fun write(uri: Uri, force: Boolean): Boolean = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "auto-backup.zip")
        try {
            // Erst hier fertig schreiben, dann kopieren. So steht im Ziel nie ein halbes Backup, weil beim Packen etwas schiefging.
            val hash = file.outputStream().use { Backup(repo).write(it) }
            if (!force && hash == prefs.backupHash) return@withContext true
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            val there = runCatching { context.contentResolver.openInputStream(uri)?.use { i -> val b = ByteArray(65536); var n = 0L; while (true) { val r = i.read(b); if (r < 0) break; n += r }; n } }.getOrNull()
            if (there != null && there != file.length()) throw IOException("Im Ziel stehen $there statt ${file.length()} Bytes")
            prefs.backupHash = hash
            prefs.backupAt = System.currentTimeMillis()
            prefs.backupFailedAt = 0
            DebugTools.log("Automatisches Backup gespeichert, ${file.length() / 1024} KB")
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            DebugTools.log("Automatisches Backup: $e")
            if (prefs.backupUri != null) prefs.backupFailedAt = System.currentTimeMillis()
            false
        } finally {
            file.delete()
        }
    }
}

/** Sieht einmal am Tag nach. Über Mobilfunk nur, wenn das letzte Backup älter als eine Woche ist. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TealspoonApp).repo
        val mobile = applicationContext.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        if (mobile && System.currentTimeMillis() - repo.prefs.backupAt < 7 * DAY_MS) return Result.success()
        return if (AutoBackup(applicationContext, repo).run() || runAttemptCount >= 3) Result.success() else Result.retry()
    }

    companion object {
        fun schedule(context: Context, on: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (!on) { manager.cancelUniqueWork("backup"); return }
            val work = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                .setInitialDelay(6, TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork("backup", ExistingPeriodicWorkPolicy.KEEP, work)
        }
    }
}
