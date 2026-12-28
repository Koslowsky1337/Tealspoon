package app.tealspoon.ui

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainActivity
import app.tealspoon.MainVm
import app.tealspoon.core.Portion
import app.tealspoon.core.RecipeMath
import app.tealspoon.data.Product
import app.tealspoon.data.RecipeFile
import app.tealspoon.data.RecipeWithItems
import app.tealspoon.data.SharedRecipe
import app.tealspoon.data.Updates
import kotlinx.coroutines.launch

/** Rezept zum Lesen, für alle ohne die App. */
fun recipeText(r: RecipeWithItems, products: List<Product>, kcal: Double, protein: Double): String = buildString {
    val byId = products.associateBy { it.id }
    append(r.recipe.name).append("\nFür ").append(amountText(r.recipe.portions.toDouble(), "Portion"))
    append(", pro Portion ").append(fmt(kcal)).append(" kcal und ").append(fmt(protein)).append(" g Eiweiß\n\nZutaten")
    r.items.forEach { i -> byId[i.productId]?.let { p -> append("\n- ").append(p.name).append(if (i.amount > 0) ", ${amountText(i.amount, p.unit)}" else "") } }
    if (r.recipe.stepList.isNotEmpty()) {
        append("\n\nZubereitung")
        r.recipe.stepList.forEachIndexed { n, s -> append("\n").append(n + 1).append(". ").append(s) }
    }
    append("\n")
}

/** Tealspoon selbst taucht in der Auswahl nicht auf, das Rezept ist ja schon hier. */
private fun send(context: Context, intent: Intent) = runCatching {
    context.startActivity(Intent.createChooser(intent, "Rezept teilen").putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java))))
}

@Composable
fun ShareSheet(vm: MainVm, r: RecipeWithItems, onClose: () -> Unit) {
    val context = LocalContext.current
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Sheet(onClose) {
        Heading("Rezept teilen", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(14.dp)
        MainButton("Als Rezeptdatei schicken", {
            scope.launch {
                val uri = FileProvider.getUriForFile(context, Updates.FILES, vm.recipeFile(r))
                send(
                    context,
                    Intent(Intent.ACTION_SEND).setType(RecipeFile.TYPE).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, r.recipe.name)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) },
                )
                onClose()
            }
        }, Modifier.fillMaxWidth())
        Txt("Eine Datei mit allen Zutaten und Nährwerten. Wer die App hat, tippt sie im Chat an und übernimmt das Rezept.", T.small, C.Soft, Modifier.padding(top = 6.dp))
        Gap(18.dp)
        LineButton("Als Text schicken", {
            val t = RecipeMath.perPortion(vm.portions(r), r.recipe.portions)
            send(context, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, r.recipe.name).putExtra(Intent.EXTRA_TEXT, recipeText(r, products, t.kcal, t.protein)))
            onClose()
        }, Modifier.fillMaxWidth())
        Txt("Zum Lesen, für alle ohne die App.", T.small, C.Soft, Modifier.padding(top = 6.dp))
    }
}

/** Öffnet die Dateiauswahl. Manche Handys erkennen den Dateityp nicht, deshalb ist alles wählbar. */
@Composable
fun rememberRecipeLoader(vm: MainVm): () -> Unit {
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.receive(uri) }
    return { load.launch(arrayOf(RecipeFile.TYPE, "text/*", "application/octet-stream")) }
}

/** Ein Rezept ist angekommen: erst ansehen, dann übernehmen. */
@Composable
fun IncomingRecipe(vm: MainVm, go: (String) -> Unit) {
    val incoming by vm.incoming.collectAsStateWithLifecycle()
    val i = incoming ?: return
    val r = i.recipe
    fun close() { vm.incoming.value = null }
    if (r != null) Preview(r, ::close) { close(); vm.takeRecipe(r) { id -> go("recipes"); go("recipe/$id") } }
    else Sheet(::close) {
        Heading("Kein Rezept gefunden", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(8.dp)
        Txt("In dieser Datei steckt kein Rezept aus Tealspoon. Bitte die Person, es noch einmal über „Rezept teilen“ und „Als Rezeptdatei schicken“ zu senden.", T.body, C.Body)
        Gap(18.dp)
        MainButton("Schließen", ::close, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Preview(r: SharedRecipe, onClose: () -> Unit, onTake: () -> Unit) = Sheet(onClose) {
    val t = remember(r) { RecipeMath.perPortion(r.items.map { Portion(it.amount, it.nutrition) }, r.portions) }
    var taken by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading(r.name, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        LabelCard {
            Txt("Pro Portion, bei ${amountText(r.portions.toDouble(), "Portion")}", T.small, C.Ink)
            Ends {
                Txt("${fmt(t.kcal)} kcal", T.mid, C.Ink, Modifier.padding(end = 12.dp))
                Txt("${fmt(t.protein, 1)} g Eiweiß", T.mid, C.Ink)
            }
        }
        MainButton("Rezept übernehmen", { if (!taken) { taken = true; onTake() } }, Modifier.fillMaxWidth())
        Txt("Zutaten, die du noch nicht hast, kommen dabei in deinen Vorrat.", T.small, C.Soft)
        Column {
            Heading(if (r.items.size == 1) "1 Zutat" else "${r.items.size} Zutaten")
            Gap(4.dp)
            Rule(C.LineStrong)
            r.items.forEach { i ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) { Txt(i.name, T.body); if (i.brand.isNotEmpty()) Txt(i.brand, T.small, C.Soft) }
                    Txt(if (i.amount > 0) amountText(i.amount, i.unit) else "Menge fehlt", T.num)
                }
                Rule()
            }
        }
    }
}
