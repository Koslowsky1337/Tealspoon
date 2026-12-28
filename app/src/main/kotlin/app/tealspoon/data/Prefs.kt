package app.tealspoon.data

import android.content.Context
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Was nur dieses Handy betrifft und deshalb nicht ins Backup gehört: Updates und das Ziel für automatische Backups. */
class Prefs(context: Context, name: String) {
    private val store = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val count = MutableStateFlow(0)
    /** Ändert sich bei jedem Speichern, damit die Oberfläche neu liest. */
    val changes: StateFlow<Int> = count

    /** Wann zuletzt nach einer neuen Version gesucht wurde, was gefunden wurde und bis wann der Hinweis ruht. */
    var updateCheckedAt by number()
    var updateFound by text()
    var updateHiddenUntil by number()

    /** Letztes gespeichertes Backup, egal ob von Hand oder automatisch. */
    var backupAt by number()
    var backupHiddenUntil by number()
    /** Ziel des automatischen Backups. Ohne Ziel ist es aus. */
    var backupUri by text()
    var backupHash by text()
    var backupFailedAt by number()
    /** So groß muss die Datei im Ziel noch werden. 0: ist angekommen. */
    var backupWaiting by number()

    /** 1: Der Rundgang nach der Einrichtung steht noch aus. */
    var guide by number()

    fun clear() {
        store.edit().clear().commit()
        count.value++
    }

    companion object { const val DEVICE = "device" }

    private fun number() = object : ReadWriteProperty<Prefs, Long> {
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = store.getLong(property.name, 0L)
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: Long) { store.edit().putLong(property.name, value).apply(); count.value++ }
    }

    private fun text() = object : ReadWriteProperty<Prefs, String?> {
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = store.getString(property.name, null)
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: String?) { store.edit().putString(property.name, value).apply(); count.value++ }
    }
}
