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
import app.tealspoon.core.BackupRule
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        prefs.backupWaiting = 0
    }

    private fun release(uri: Uri) = runCatching { context.contentResolver.releasePersistableUriPermission(uri, access) }

    /** Sichert, wenn sich seit dem letzten Mal etwas geändert hat. force: auf jeden Fall. */
    suspend fun run(force: Boolean = false): Boolean = prefs.backupUri?.let { write(Uri.parse(it), force) } ?: true

    /**
     * Liest nach, ob alles angekommen ist. Eine Cloud zeigt nach dem Schreiben manchmal noch kurz die alte Datei.
     * Dann gilt das Backup erst einmal als gespeichert, und beim nächsten Mal wird noch einmal nachgesehen.
     */
    private suspend fun confirm(uri: Uri, expected: Long) {
        var there = size(uri)
        repeat(3) { if (there != null && there != expected) { delay(1_500); there = size(uri) } }
        if (there == null || there == expected) { prefs.backupWaiting = 0; return }
        DebugTools.log("Automatisches Backup: im Ziel stehen $there statt $expected Bytes")
        val again = prefs.backupWaiting > 0 && System.currentTimeMillis() - prefs.backupAt > DAY_MS / 2
        if (again || BackupRule.cloud(uri.authority) == null) throw IOException("Die Datei ist nicht vollständig angekommen")
        prefs.backupWaiting = expected
    }

    private fun size(uri: Uri): Long? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            var n = 0L
            while (true) { val r = input.read(buffer); if (r < 0) break; n += r }
            n
        }
    }.getOrNull()

    private suspend fun write(uri: Uri, force: Boolean): Boolean = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "auto-backup.zip")
        try {
            // Erst hier fertig schreiben, dann kopieren. So steht im Ziel nie ein halbes Backup, weil beim Packen etwas schiefging.
            val hash = file.outputStream().use { Backup(repo).write(it) }
            val waiting = prefs.backupWaiting
            if (waiting > 0 && size(uri) == waiting) prefs.backupWaiting = 0
            if (!force && hash == prefs.backupHash && prefs.backupWaiting == 0L) return@withContext true
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            confirm(uri, file.length())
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
