package app.tealspoon

import android.app.Application
import app.tealspoon.data.AppDb
import app.tealspoon.data.BackupWorker
import app.tealspoon.data.CheckWorker
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Prefs
import app.tealspoon.data.Repo

class TealspoonApp : Application() {
    val repo: Repo by lazy {
        Repo(this, AppDb.open(this), OpenFoodFacts("Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)"))
    }

    override fun onCreate() {
        super.onCreate()
        DebugTools.install(this)
        CheckWorker.schedule(this)
        BackupWorker.schedule(this, Prefs(this, Prefs.DEVICE).backupUri != null)
    }
}
