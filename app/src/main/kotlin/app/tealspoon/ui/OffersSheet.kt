package app.tealspoon.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.tealspoon.core.Offers
import app.tealspoon.data.Product

/** Öffnet die Suche im Browser. Erst dieser Aufruf überträgt etwas, und nur den Begriff. */
private fun open(context: Context, term: String): Boolean = runCatching {
    // Mit diesem Zusatz öffnen Chrome, Firefox und andere die Seite über der App. Zurück führt wieder in die Auswahl.
    val overlay = Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }
    context.startActivity(Intent(Intent.ACTION_VIEW, Offers.url(term).toUri()).putExtras(overlay))
}.isSuccess

/** Suchbegriffe für ein Produkt. Bleibt offen, damit man nach einer leeren Suche gleich den nächsten nehmen kann. */
@Composable
fun OffersSheet(name: String, product: Product?, onRemember: (Product, String) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    val context = LocalContext.current
    val terms = remember(name, product) { Offers.terms(product?.name ?: name, product?.brand.orEmpty(), product?.hintList.orEmpty(), product?.offerTerm) }
    var seen by rememberSaveable { mutableStateOf(listOf<String>()) }
    var other by rememberSaveable { mutableStateOf("") }
    var failed by rememberSaveable { mutableStateOf(false) }
    fun search(term: String) { failed = !open(context, term); if (!failed && term !in seen) seen = seen + term }
    fun searchOther() {
        val term = other.trim()
        if (term.isEmpty()) return
        product?.let { onRemember(it, term) }
        other = ""
        search(term)
    }

    Column {
        Heading("Angebote suchen", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(4.dp)
        Txt("Öffnet ${Offers.SITE}. Nichts dabei? Komm zurück und nimm den nächsten Begriff.", T.body, C.Body)
        Gap(12.dp)
        Rule(C.LineStrong)
        terms.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Angebote öffnen") { search(t.text) }.padding(vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(t.text, T.medium, if (t.text in seen) C.Soft else C.Text)
                    Txt(if (t.text in seen) "schon angesehen" else t.hint, T.small, C.Soft)
                }
                Icon(I.Out, null, tint = C.Teal, modifier = Modifier.size(22.dp))
            }
            Rule()
        }
        Gap(14.dp)
        val field = @Composable { m: Modifier -> Field("Anderer Begriff", other, { other = it.take(60) }, m, onDone = ::searchOther) }
        if (roomy()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            field(Modifier.weight(1f))
            LineButton("Suchen", ::searchOther, enabled = other.isNotBlank())
        } else {
            field(Modifier.fillMaxWidth())
            Gap(10.dp)
            LineButton("Suchen", ::searchOther, Modifier.fillMaxWidth(), enabled = other.isNotBlank())
        }
        if (failed) { Gap(12.dp); Hint("Auf diesem Gerät ist kein Browser eingerichtet.", warn = true) }
        Gap(12.dp)
        Hint("Stell dort einmal deinen Ort ein, über die Stecknadel oben rechts. Sonst passen die Angebote nicht zu deiner Gegend.")
        Gap(12.dp)
        Txt("Übertragen wird nur der Suchbegriff, nicht dein Standort." + if (product != null) " Deinen eigenen Begriff merkt sich die App für dieses Produkt." else "", T.small, C.Soft)
    }
}
