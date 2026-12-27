package app.tealspoon

import android.app.Application
import androidx.compose.runtime.Composable

/** In der normalen App ohne Funktion. Der Testbereich steckt nur in der Test-App (src/debug). */
object DebugTools {
    fun install(app: Application) = Unit
    fun started() = Unit
    fun log(text: String) = Unit
}

@Composable
fun DebugSection(vm: MainVm) = Unit
