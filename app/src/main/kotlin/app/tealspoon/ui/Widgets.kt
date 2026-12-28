package app.tealspoon.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tealspoon.core.FoodIcons
import app.tealspoon.core.Nutrition
import app.tealspoon.data.FoodGroup
import app.tealspoon.data.Product
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Genug Platz, um Dinge nebeneinander zu zeigen? Auf kleinen Bildschirmen und mit großer Schrift stehen sie untereinander. */
@Composable
fun roomy(): Boolean = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale >= 330

/** Breite einer Zahlenspalte. Sie wächst mit der Schrift ein Stück mit. */
@Composable
fun col(width: Dp): Dp = width * LocalDensity.current.fontScale.coerceIn(1f, 1.35f)

/** Bricht ein Wort mitten durch? */
fun splitsWord(l: TextLayoutResult): Boolean {
    val text = l.layoutInput.text.text
    return (0 until l.lineCount - 1).any { val e = l.getLineEnd(it); e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit() }
}

/**
 * Text der App. Passt ein Wort nicht in die Zeile, wird es richtig getrennt.
 * fit: für Knöpfe, Reiter und Zahlen. Dort wird stattdessen die Schrift etwas kleiner.
 */
@Composable
fun Txt(
    text: String, style: TextStyle = T.body, color: Color = C.Text, modifier: Modifier = Modifier,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, fit: Boolean = false,
) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var hyphens by remember(text, style) { mutableStateOf(false) }
    val now = when {
        scale < 1f -> style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale)
        hyphens -> style.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de"))
        else -> style
    }
    Text(
        text, modifier = modifier, style = now, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        onTextLayout = { l ->
            if (splitsWord(l) || fit && maxLines == 1 && l.didOverflowHeight) {
                val need = l.multiParagraph.intrinsics.let { if (maxLines == 1) it.maxIntrinsicWidth else it.minIntrinsicWidth }
                if (!fit) hyphens = true
                else if (scale > .5f) scale = (scale * l.layoutInput.constraints.maxWidth / need).coerceIn(.5f, scale * .95f)
            }
        },
    )
}

/** Links und rechts, solange beides in eine Zeile passt, sonst untereinander. */
@Composable
fun Ends(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) { content() }

/** Zwei Eingabefelder nebeneinander, bei wenig Platz untereinander. */
@Composable
fun FieldPair(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    if (roomy()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }
    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { a(Modifier.fillMaxWidth()); b(Modifier.fillMaxWidth()) }
}

@Composable
fun Heading(text: String, style: TextStyle = T.h2, color: Color = C.Text, modifier: Modifier = Modifier, fit: Boolean = false) =
    Txt(text, style, color, modifier.semantics { heading() }, fit = fit)

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = C.Surface, fg: Color = C.Text, enabled: Boolean = true) {
    Box(
        modifier.size(46.dp).clip(CircleShape).background(bg).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = if (enabled) fg else fg.copy(alpha = .35f), modifier = Modifier.size(22.dp)) }
}

/** Kopfzeile einer Unterseite mit Zurück-Knopf. */
@Composable
fun TopLine(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onBack != null) RoundButton(I.Back, "Zurück", onBack)
        Heading(title, T.h1, modifier = Modifier.weight(1f).padding(start = if (onBack == null) 4.dp else 0.dp), fit = true)
        actions()
    }
}

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, bg: Color = C.Teal, fg: Color = C.Ink) {
    Box(
        modifier.heightIn(min = 50.dp).clip(Corner).background(if (enabled) bg else bg.copy(alpha = .35f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, T.button, fg, align = TextAlign.Center, fit = true) }
}

@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = C.Teal, enabled: Boolean = true) {
    Box(
        modifier.heightIn(min = 50.dp).clip(Corner).border(1.5.dp, if (enabled) color else color.copy(alpha = .35f), Corner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, T.button, if (enabled) color else color.copy(alpha = .35f), align = TextAlign.Center, fit = true) }
}

/** Das helle Etikett: das wiederkehrende Element der App. */
@Composable
fun LabelCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(Corner).background(C.Label).padding(padding), content = content)

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(Corner).background(C.Surface).padding(16.dp), content = content)

@Composable
fun Rule(color: Color = C.Line) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, fg: Color = C.Text, enabled: Boolean = true) {
    val alpha = if (enabled) 1f else .35f
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) C.Teal else C.Raised.copy(alpha = if (enabled) 1f else .5f))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick).semantics { selected = on }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, T.button.copy(fontSize = T.small.fontSize), (if (on) C.Ink else fg).copy(alpha = alpha), align = TextAlign.Center, fit = true) }
}

/** Umschalter mit gleich breiten Feldern. */
@Composable
fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, light: Boolean = false) {
    Row(modifier.fillMaxWidth().clip(Corner).background(if (light) C.LabelTint else C.Surface).padding(3.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                    .background(if (!on) Color.Transparent else if (light) C.Ink else C.Active)
                    .clickable(role = Role.Tab) { onSelect(i) }.semantics { this.selected = on }.padding(4.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(l, T.button.copy(fontSize = T.small.fontSize), if (light) (if (on) C.Label else C.Ink) else if (on) C.Text else C.Soft, align = TextAlign.Center, fit = true) }
        }
    }
}

/**
 * Eingabefeld. Die Eingabetaste springt ins nächste Feld, beim letzten ruft sie [onDone] auf oder schließt die Tastatur.
 * Springt der Cursor in ein Zahlenfeld, ist der alte Wert markiert (select), und die erste Ziffer ersetzt ihn. Antippen setzt den Cursor wie gewohnt.
 */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    number: Boolean = false, suffix: String? = null, error: String? = null, hint: String? = null,
    bg: Color = C.Surface, last: Boolean = false, select: Boolean = true, target: Boolean = false, onDone: (() -> Unit)? = null,
) {
    var state by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var before by remember { mutableStateOf(value) }
    val shown = when {
        // Der Cursor springt gleich hierher (target). Die Markierung muss vorher stehen, sonst landet eine schnell getippte Ziffer an der falschen Stelle.
        target -> TextFieldValue(value, TextRange(if (select) 0 else value.length, value.length))
        value != before && value != state.text -> TextFieldValue(value, TextRange(value.length))  // von außen geändert
        else -> state.copy(text = value)
    }
    // Nach einem Sprung steht die Markierung schon. Android meldet den Fokus etwas später, bis dahin kann bereits eine Ziffer getippt sein.
    var placed by remember { mutableStateOf(false) }
    SideEffect { before = value; if (state != shown) state = shown; if (target) placed = true }
    var focused by remember { mutableStateOf(false) }
    TextField(
        value = shown,
        onValueChange = { new ->
            val v = new.text
            val typed = v != state.text  // Beim Verlassen meldet sich das Feld noch einmal, ohne dass getippt wurde.
            state = new
            if (typed && (!number || v.length <= 8 && v.all { it.isDigit() || it == ',' || it == '.' })) onChange(v)
        },
        modifier = modifier.onFocusChanged {
            if (number && it.isFocused && !focused && !placed) state = state.copy(selection = TextRange(if (select) 0 else state.text.length, state.text.length))
            if (it.isFocused) placed = false
            focused = it.isFocused
        }.defaultMinSize(minWidth = 60.dp),
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = suffix?.let { { Text(it) } },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = true,
        shape = Corner,
        textStyle = T.strong.copy(fontSize = T.h2.fontSize),
        keyboardOptions = KeyboardOptions(
            capitalization = if (number) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (last || onDone != null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = bg, unfocusedContainerColor = bg, errorContainerColor = bg,
            focusedIndicatorColor = C.Teal, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = C.Warn,
            focusedLabelColor = C.Teal, unfocusedLabelColor = C.Soft, errorLabelColor = C.Warn,
            focusedTextColor = C.Text, unfocusedTextColor = C.Text, errorTextColor = C.Text,
            focusedSuffixColor = C.Soft, unfocusedSuffixColor = C.Soft, cursorColor = C.Teal, errorCursorColor = C.Teal,
            focusedSupportingTextColor = C.Soft, unfocusedSupportingTextColor = C.Soft, errorSupportingTextColor = C.Warn,
        ),
    )
}

/** Setzt den Cursor ins Feld, sobald das Blatt offen ist. Danach kann man sofort tippen. */
@Composable
fun rememberAutoFocus(): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(300)
        runCatching { focus.requestFocus() }
    }
    return Modifier.focusRequester(focus)
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    TextField(
        value, onChange, modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(I.Search, null, tint = C.Soft) },
        trailingIcon = if (value.isEmpty()) null else {
            { Icon(I.Close, "Suche leeren", tint = C.Soft, modifier = Modifier.clip(CircleShape).clickable { onChange("") }.padding(10.dp)) }
        },
        singleLine = true, shape = Corner,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface,
            focusedIndicatorColor = C.Teal, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = C.Text, unfocusedTextColor = C.Text, focusedPlaceholderColor = C.Soft, unfocusedPlaceholderColor = C.Soft, cursorColor = C.Teal,
        ),
    )
}

/** Zähler mit Minus und Plus. */
@Composable
fun Stepper(text: String, onLess: () -> Unit, onMore: () -> Unit, less: String, more: String, bg: Color = C.Surface, width: Dp = 48.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(I.Minus, less, onLess, bg = bg)
        Txt(text, T.mid, modifier = Modifier.widthIn(min = width).padding(horizontal = 6.dp), align = TextAlign.Center)
        RoundButton(I.Plus, more, onMore, bg = bg)
    }
}

/** Foto eines Produkts, sonst ein passendes Bildchen, sonst das Symbol seiner Lebensmittelgruppe. */
@Composable
fun Thumb(p: Product, dir: File, size: Dp = 44.dp) = Picture(p.imageFile?.let { File(dir, it) }, FoodGroup.of(p.blsCode), size, p.name, FoodIcons.of(p.name, p.blsCode))

@Composable
fun Picture(file: File?, group: FoodGroup?, size: Dp, name: String, icon: String? = null, bg: Color = C.Raised) {
    val context = LocalContext.current
    val drawn = remember(icon) { icon?.let { FoodPictures.get(context, it) } }
    val bmp by produceState<ImageBitmap?>(null, file?.path) {
        value = if (file == null) null else withContext(Dispatchers.IO) {
            val o = BitmapFactory.Options().apply { inSampleSize = if (size > 100.dp) 1 else 4 }
            runCatching { BitmapFactory.decodeFile(file.path, o)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(size).clip(Corner).background(if (bmp != null) Color.White else bg), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, contentDescription = "Bild von $name", modifier = Modifier.size(size), contentScale = ContentScale.Fit)
        else if (drawn != null) Image(drawn, contentDescription = null, modifier = Modifier.size(size * .72f))
        else Icon(group?.let(I::group) ?: I.Box, contentDescription = null, tint = C.Soft, modifier = Modifier.size(size * .58f))
    }
}

/** Nährwerttabelle auf dem hellen Etikett. */
@Composable
fun NutritionTable(n: Nutrition, unit: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 5.dp)) {
        Txt("Nährwerte", T.strong, C.Ink, Modifier.weight(1f))
        Txt("pro 100 $unit", T.strong, C.Ink)
    }
    Nutrition.rows(n).filter { it.value != null }.forEach { r ->
        val bold = r.label == "Brennwert" || r.label == "Eiweiß"
        val st = if (bold) T.strong else T.body
        Rule(C.LabelLine)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Txt(r.label, st, C.Ink, Modifier.weight(1f).padding(start = if (r.label.startsWith("davon")) 14.dp else 0.dp))
            Txt("${fmt(r.value!!, r.digits)} ${r.unit}", st, C.Ink)
        }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, warn: Boolean = false, icon: ImageVector = if (warn) I.Warn else I.Info) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = if (warn) C.Warn else C.Soft, modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Txt(text, T.body, C.Body, Modifier.weight(1f))
    }
}

@Composable
fun Empty(title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(title)
        Txt(text, T.body, C.Body)
        Spacer(Modifier.height(4.dp))
        action()
    }
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, track: Color = C.Raised, height: Dp = 10.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(2.dp)).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(color))
    }
}

/** Ein Monat als Raster von Montag bis Sonntag. first ist der erste Tag des Monats. */
@Composable
fun MonthGrid(first: Long, cell: @Composable RowScope.(day: Long, number: Int, modifier: Modifier) -> Unit) {
    val start = LocalDate.ofEpochDay(first)
    val lead = start.dayOfWeek.value - 1
    val length = start.lengthOfMonth()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { WEEKDAYS.forEach { Txt(it, T.small, C.Soft, Modifier.weight(1f), TextAlign.Center) } }
        for (week in 0 until (lead + length + 6) / 7) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (d in 0 until 7) {
                val n = week * 7 + d - lead + 1
                if (n in 1..length) cell(first + n - 1, n, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun GapW(w: Dp) = Spacer(Modifier.width(w))
