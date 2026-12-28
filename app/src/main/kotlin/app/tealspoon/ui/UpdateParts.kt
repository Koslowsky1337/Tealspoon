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
import app.tealspoon.DebugTools
import app.tealspoon.MainVm
import app.tealspoon.UpdateUi

/** Hinweis auf der Startseite. */
@Composable
fun UpdateCard(vm: MainVm, u: UpdateUi) = Panel {
    Heading("Neue Version ${u.found?.version}")
    Gap(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UpdatePart(vm, u)
        if (u.progress == null) LineButton("Später", { vm.hideUpdate() }, Modifier.fillMaxWidth(), color = C.Outline)
    }
}

/** Nachsehen, laden, installieren. Steht in einer Spalte mit Abständen. */
@Composable
fun UpdatePart(vm: MainVm, u: UpdateUi) {
    val context = LocalContext.current
    val found = u.found
    fun load() = vm.loadUpdate { file -> runCatching { vm.repo.updates.install(context, file) }.onFailure { DebugTools.log("Installieren: $it") } }
    if (found == null) {
        Txt("Installiert ist Version ${BuildConfig.VERSION_NAME}. Einmal am Tag sieht die App nach, ob es eine neue gibt.", T.body, C.Body)
        LineButton(if (u.searching) "Sucht …" else "Nach Updates suchen", { vm.searchUpdate() }, Modifier.fillMaxWidth(), enabled = !u.searching)
    } else {
        if (found.news.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            found.news.take(6).forEach { n ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Txt("•", T.strong, C.Teal); Txt(n, T.body, C.Body, Modifier.weight(1f)) }
            }
        }
        when {
            u.progress != null -> {
                Bar(u.progress, C.Teal)
                Txt("Lädt, ${fmt(u.progress * 100.0)} % von ${megabytes(found.size)}", T.small, C.Soft)
                LineButton("Abbrechen", { vm.stopLoading() }, Modifier.fillMaxWidth(), color = C.Outline)
            }
            u.file != null -> {
                MainButton("Installieren", ::load, Modifier.fillMaxWidth())
                Txt("Fragt Android, ob Tealspoon Apps installieren darf, erlaube es und tippe dann noch einmal auf „Installieren“. Deine Daten bleiben erhalten.", T.small, C.Soft)
            }
            else -> {
                MainButton("Herunterladen und installieren", ::load, Modifier.fillMaxWidth())
                Txt("${megabytes(found.size)}. Deine Daten bleiben erhalten.", T.small, C.Soft)
            }
        }
    }
    u.message?.let { Hint(it) }
}

private fun megabytes(bytes: Long) = "${fmt(bytes / 1_000_000.0)} MB"
