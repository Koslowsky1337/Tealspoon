package app.tealspoon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Läuft einmal am Tag und prüft nur Produkte, deren letzte Prüfung 90 Tage her ist. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TealspoonApp).repo
        val s = repo.checkProducts(pause = { delay(PAUSE_MS) })
        if (s.changed > 0) {
            Notify.show(
                applicationContext, Notify.REVIEW_ID, "Nährwerte haben sich geändert",
                if (s.changed == 1) "Ein Produkt wartet auf deine Prüfung." else "${s.changed} Produkte warten auf deine Prüfung.", Open.REVIEW,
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
            val no = PendingIntent.getBroadcast(
                applicationContext, 3, Intent(applicationContext, SportNoReceiver::class.java).putExtra("day", day),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            Notify.show(applicationContext, Notify.SPORT_ID, "Hast du heute Sport gemacht?", "Antworte hier oder tippe, um die App zu öffnen.", Open.SPORT) {
                addAction(0, "Ja, eintragen", Notify.open(applicationContext, Open.SPORT_YES))
                addAction(0, "Nein", no)
            }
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

/** Merkt sich "Nein" direkt aus der Benachrichtigung, ohne die App zu öffnen. */
class SportNoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val day = intent.getLongExtra("day", 0)
        val app = context.applicationContext as TealspoonApp
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (day > 0) app.repo.dao.upsert(SportDay(day, SportAnswer.NO))
                NotificationManagerCompat.from(app).cancel(Notify.SPORT_ID)
            } finally {
                result.finish()
            }
        }
    }
}

/** Wohin ein Tipp auf eine Benachrichtigung führt. */
object Open {
    const val EXTRA = "open"
    const val SPORT = "sport"
    const val SPORT_YES = "sport_yes"
    const val REVIEW = "review"
}

object Notify {
    private const val CHANNEL = "hints"
    const val REVIEW_ID = 1
    const val SPORT_ID = 2

    fun open(context: Context, target: String): PendingIntent = PendingIntent.getActivity(
        context, target.hashCode(),
        Intent(context, MainActivity::class.java).setAction("app.tealspoon.$target").putExtra(Open.EXTRA, target)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun show(context: Context, id: Int, title: String, text: String, target: String, more: NotificationCompat.Builder.() -> Unit = {}) {
        val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Hinweise", NotificationManager.IMPORTANCE_DEFAULT))
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open(context, target)).setAutoCancel(true)
            .apply(more)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
