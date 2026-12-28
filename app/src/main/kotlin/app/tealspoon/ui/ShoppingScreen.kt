package app.tealspoon.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainVm
import app.tealspoon.PLAN_DAYS
import app.tealspoon.core.Periods
import app.tealspoon.core.Shopping
import app.tealspoon.core.ShoppingItem
import app.tealspoon.data.ShoppingPlan
import app.tealspoon.today
import java.time.LocalDate

private fun short(day: Long) = LocalDate.ofEpochDay(day).let { "${it.dayOfMonth}.${it.monthValue}." }

/** Einkaufsliste aus dem Essensplan. start: 0 nächste 7 Tage, 1 nächste Woche, 2 alles Geplante. */
@Composable
fun ShoppingScreen(vm: MainVm, start: Int, back: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val diary by vm.diary.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    var choice by rememberSaveable { mutableIntStateOf(start) }
    var have by remember { mutableStateOf(emptySet<Long>()) }
    var copied by remember { mutableStateOf(false) }
    var offers by remember { mutableStateOf<ShoppingItem?>(null) }
    val next = Periods.week(today()).let { it.first + 7..it.last + 7 }
    val range = when (choice) { 0 -> today()..today() + 6; 1 -> next; else -> today()..today() + PLAN_DAYS }
    val entries = remember(diary, range) { diary.filter { it.planned && it.day in range } }
    val items = remember(entries, products, recipes) { Shopping.build(ShoppingPlan.needs(entries, products, recipes)) }
    val buy = items.filter { it.productId !in have }

    fun text(): String {
        val from = entries.minOf { it.day }
        val to = entries.maxOf { it.day }
        return Shopping.text(if (from == to) "Einkaufsliste für ${short(from)}" else "Einkaufsliste ${short(from)} bis ${short(to)}", buy)
    }

    Column(Modifier.fillMaxSize()) {
        TopLine("Einkaufsliste", back) { RoundButton(I.Info, "Hilfe", { go("help?topic=shopping") }) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Chips { listOf("Nächste 7 Tage", "Nächste Woche", "Alles Geplante").forEachIndexed { i, l -> Chip(l, choice == i, { choice = i; copied = false }) } }
            if (items.isEmpty()) {
                Empty("Noch nichts geplant", "Trag an kommenden Tagen ein, was du essen willst. Hier steht dann, was du dafür brauchst.") {
                    MainButton("Morgen planen", { vm.view.value = 0; vm.day.value = today() + 1; back() }, Modifier.fillMaxWidth())
                }
                return@Column
            }
            Txt("Tippe an, was du schon zu Hause hast. Das Schild daneben sucht Angebote.", T.body, C.Body)
            items.groupBy { it.aisle }.forEach { (aisle, list) ->
                Column {
                    Heading(aisle.label)
                    Gap(4.dp)
                    Rule(C.LineStrong)
                    list.forEach { i ->
                        val off = i.productId in have
                        Row(
                            Modifier.fillMaxWidth().toggleable(off, role = Role.Checkbox) { have = if (off) have - i.productId else have + i.productId; copied = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val strike = if (off) TextDecoration.LineThrough else null
                            Txt(i.name, T.medium.copy(textDecoration = strike), if (off) C.Soft else C.Text, Modifier.weight(1f).padding(vertical = 8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Txt(Shopping.amount(i.amount, i.unit), T.num.copy(textDecoration = strike), if (off) C.Soft else C.Text)
                                i.packs?.let { Txt(if (it == 1) "1 Packung" else "$it Packungen", T.small, C.Soft) }
                            }
                            // Ein Platz für beides: Was man schon hat, braucht keine Angebote mehr.
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                if (off) Icon(I.Check, "Schon da", tint = C.Teal, modifier = Modifier.size(24.dp))
                                else if (i.unit != "Portion") IconButton({ offers = i }) { Icon(I.Tag, "Angebote für ${i.name}", tint = C.Teal, modifier = Modifier.size(22.dp)) }
                            }
                        }
                        Rule()
                    }
                }
            }
            Txt("Rezepte sind in ihre Zutaten zerlegt. Die Zahl der Packungen ist aus der Packungsgröße berechnet.", T.small, C.Soft)
        }
        if (items.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton("Liste teilen", {
                vm.countList()
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Einkaufsliste").putExtra(Intent.EXTRA_TEXT, text())
                context.startActivity(Intent.createChooser(send, "Einkaufsliste teilen"))
            }, Modifier.weight(1f), enabled = buy.isNotEmpty())
            LineButton(if (copied) "Kopiert" else "Kopieren", {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Einkaufsliste", text()))
                if (!copied) vm.countList()
                copied = true
            }, Modifier.weight(1f), enabled = buy.isNotEmpty())
        }
    }
    offers?.let { i -> OffersSheet(i.name, products.firstOrNull { it.id == i.productId }, { p, term -> vm.rememberOffer(p, term) }, { offers = null }) }
}
