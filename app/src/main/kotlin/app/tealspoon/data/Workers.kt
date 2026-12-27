package app.tealspoon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.tealspoon.MainActivity
import app.tealspoon.R
import app.tealspoon.TealspoonApp
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

/** Läuft einmal am Tag und prüft nur Produkte, deren letzte Prüfung 90 Tage her ist. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TealspoonApp).repo
        val s = repo.checkProducts(pause = { delay(PAUSE_MS) })
        if (s.changed > 0) {
            Notify.show(
                applicationContext, 1, "Nährwerte haben sich geändert",
                if (s.changed == 1) "Ein Produkt wartet auf deine Prüfung." else "${s.changed} Produkte warten auf deine Prüfung.",
            )
        }
        return Result.success()
    }

    companion object {
        /** Open Food Facts erlaubt 15 Abfragen pro Minute, die App bleibt darunter. */
        const val PAUSE_MS = 5_000L

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("check", ExistingPeriodicWorkPolicy.KEEP, work)
        }
    }
}

/** Erinnert nach der Antwort "Später" noch einmal an die Sportfrage. */
class SportReminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val day = inputData.getLong("day", 0)
        val answer = (applicationContext as TealspoonApp).repo.dao.sportDay(day)?.answer
        if (answer == SportAnswer.LATER) {
            Notify.show(applicationContext, 2, "Hast du heute Sport gemacht?", "Tippe hier, um es einzutragen.")
        }
        return Result.success()
    }

    companion object {
        /** Heute um 20 Uhr, oder in zwei Stunden, wenn es schon später ist. */
        fun schedule(context: Context, day: Long) {
            if (day != LocalDate.now().toEpochDay()) return
            val now = LocalDateTime.now()
            val evening = now.toLocalDate().atTime(LocalTime.of(20, 0))
            val at = if (now.plusMinutes(30).isBefore(evening)) evening else now.plusHours(2)
            val work = OneTimeWorkRequestBuilder<SportReminder>()
                .setInitialDelay(Duration.between(now, at).toMinutes(), TimeUnit.MINUTES)
                .setInputData(workDataOf("day" to day))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("sport", ExistingWorkPolicy.REPLACE, work)
        }
    }
}

object Notify {
    private const val CHANNEL = "hints"

    fun show(context: Context, id: Int, title: String, text: String) {
        val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Hinweise", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
