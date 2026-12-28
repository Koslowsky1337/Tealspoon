package app.tealspoon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tealspoon.BuildConfig
import app.tealspoon.MainVm
import app.tealspoon.UpdateUi

/** Hinweis auf der Startseite. */
@Composable
fun UpdateCard(vm: MainVm, u: UpdateUi) = Panel {
    Heading("Neue Version ${u.found?.version}")
    Gap(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UpdatePart(vm, u)
        LineButton("Später", { vm.hideUpdate() }, Modifier.fillMaxWidth(), color = C.Outline)
    }
}

/** Nachsehen und laden. Steht in einer Spalte mit Abständen. */
@Composable
fun UpdatePart(vm: MainVm, u: UpdateUi) {
    val context = LocalContext.current
    val found = u.found
    if (found == null) {
        Txt("Installiert ist Version ${BuildConfig.VERSION_NAME}. Bei jedem Öffnen sieht die App nach, ob es eine neue gibt.", T.body, C.Body)
        LineButton(if (u.searching) "Sucht …" else "Nach Updates suchen", { vm.searchUpdate() }, Modifier.fillMaxWidth(), enabled = !u.searching)
    } else {
        if (found.news.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            found.news.take(6).forEach { n ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Txt("•", T.strong, C.Teal); Txt(n, T.body, C.Body, Modifier.weight(1f)) }
            }
        }
        MainButton("Herunterladen", { vm.loadUpdate(context) }, Modifier.fillMaxWidth())
        Txt("Dein Browser lädt die Datei${if (found.size > 0) ", ${megabytes(found.size)}" else ""}. Öffne sie danach und tippe auf „Aktualisieren“. Deine Daten bleiben erhalten.", T.small, C.Soft)
    }
    u.message?.let { Hint(it) }
}

private fun megabytes(bytes: Long) = "${fmt(bytes / 1_000_000.0)} MB"
