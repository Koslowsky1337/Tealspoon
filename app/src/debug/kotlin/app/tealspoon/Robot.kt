package app.tealspoon

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.toSize
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import app.tealspoon.data.AppDb
import app.tealspoon.data.OffProduct
import app.tealspoon.data.OffResult
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Repo
import app.tealspoon.data.Update
import app.tealspoon.data.Updates
import app.tealspoon.ui.Guide
import app.tealspoon.ui.TealspoonTheme
import app.tealspoon.ui.splitsWord
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val AGENT = "Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)"

/** Produktdatenbank mit erfundenen Packungen, damit auch schlechte Antworten geprüft werden. Alles andere fragt die echte Datenbank. */
class Shelf : OpenFoodFacts(AGENT) {
    var offline = false
    var busy = false
    val stock = mutableMapOf<String, OffProduct>()

    override suspend fun product(barcode: String): OffResult = when {
        !barcode.startsWith("20000000") -> super.product(barcode)
        offline -> OffResult.Offline
        busy -> OffResult.Busy
        else -> stock[barcode]?.let { OffResult.Found(it) } ?: OffResult.NotFound
    }

    companion object {
        const val MILK = "2000000000114"
        const val COOKIES = "2000000000220"
        const val JAM = "2000000000336"
        const val UNKNOWN = "2000000000442"
        const val UNKNOWN_2 = "2000000000558"
        const val COOKIES_2 = "2000000000664"

        fun item(barcode: String, name: String, pack: String, kcal: Double, protein: Double?, unit: String = "g", serving: Double? = null) = OffProduct(
            barcode, name, "Testhof", pack, unit, kcal, protein, 3.5, 2.3, 4.8, 4.8, 0.0, 0.1, serving, null,
        )
    }
}

/** Update-Quelle ohne Internet. */
class FakeUpdates : Updates() {
    var next = Update("1.0.5", 5, emptyList(), "", 1)
    var offline = false
    var asked = 0
    override val installed = 100

    override suspend fun latest(): Update = if (offline.also { asked++ }) throw IOException("offline") else next
}

/** Andere Bildschirme, auf demselben Handy nachgestellt. */
data class Look(val name: String, val widthDp: Int?, val font: Float)

/** Die echte App-Oberfläche mit einer Datenbank im Arbeitsspeicher. Der Selbsttest bedient sie, die eigenen Daten bleiben unberührt. */
class TourActivity : ComponentActivity() {
    lateinit var repo: Repo
    lateinit var vm: MainVm
    lateinit var updates: FakeUpdates
    val shelf = Shelf()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply {
            setLocale(Locale.GERMANY)
            uiMode = Configuration.UI_MODE_NIGHT_YES
            look?.let { l ->
                fontScale = l.font
                val m = newBase.resources.displayMetrics
                l.widthDp?.let { densityDpi = minOf(m.widthPixels, m.heightPixels) * 160 / it }
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val db = Room.inMemoryDatabaseBuilder(applicationContext, AppDb::class.java).build()
        updates = FakeUpdates()
        repo = Repo(applicationContext, db, shelf, "images-tour", updates = updates)
        repo.prefs.clear()
        vm = MainVm(application, repo)
        setContent { TealspoonTheme { Root(vm) } }
        ready?.complete(this)
    }

    /** Statt den Browser oder andere Apps zu öffnen, merkt sich der Rundgang nur, was sie bekommen hätten. */
    var opened: String? = null
    var shared: String? = null
    var sharedFile: Uri? = null

    override fun startActivity(intent: Intent, options: Bundle?) {
        when (intent.action) {
            Intent.ACTION_VIEW -> opened = intent.dataString
            Intent.ACTION_CHOOSER -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let {
                shared = it.getStringExtra(Intent.EXTRA_TEXT)
                sharedFile = IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java)
            }
            else -> super.startActivity(intent, options)
        }
    }

    /** Antwortet anstelle von Kamera-App, Galerie und Dateiauswahl. Ohne Antwort öffnen sie sich wie sonst. */
    var answer: ((Intent) -> Intent?)? = null

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        val reply = answer?.invoke(intent)
        @Suppress("DEPRECATION")
        if (reply == null) super.startActivityForResult(intent, requestCode, options)
        else window.decorView.post { activityResultRegistry.dispatchResult(requestCode, RESULT_OK, reply) }
    }

    override fun onDestroy() {
        super.onDestroy()
        vm.viewModelScope.cancel()
        File(filesDir, "images-tour").deleteRecursively()
        repo.prefs.clear()
        ready = null
    }

    companion object {
        var ready: CompletableDeferred<TourActivity>? = null
        var look: Look? = null
    }
}

class RobotError(text: String) : Exception(text)

/** Findet Texte und Knöpfe wie ein Vorleseprogramm und tippt sie an. */
class Robot(private val activity: TourActivity) {
    private fun owner(c: Context?): Activity? = when (c) { is Activity -> c; is ContextWrapper -> owner(c.baseContext); else -> null }

    private fun roots(v: View): List<ViewRootForTest> =
        (if (v is ViewRootForTest && owner(v.context) === activity) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { roots(g.getChildAt(it)) } } ?: emptyList())

    /** Vor Android 10 gibt es dafür keinen offiziellen Weg. */
    @Suppress("UNCHECKED_CAST", "PrivateApi", "DiscouragedPrivateApi")
    private fun windows(): List<View> = if (Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews() else {
        val type = Class.forName("android.view.WindowManagerGlobal")
        (type.getDeclaredField("mViews").apply { isAccessible = true }.get(type.getMethod("getInstance").invoke(null)) as List<View>).toList()
    }

    /** Zuletzt geöffnete Fenster zuerst, damit ein offenes Blatt vor der Seite dahinter kommt. */
    private fun nodes(merged: Boolean = true): List<SemanticsNode> =
        windows().asReversed().flatMap { roots(it) }.flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged) }

    private fun texts(n: SemanticsNode): List<String> =
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)

    private suspend fun find(what: String, ms: Long, scroll: Boolean = true, test: (SemanticsNode) -> Boolean): SemanticsNode {
        val start = System.currentTimeMillis()
        while (true) {
            nodes().firstOrNull(test)?.let { return it }
            val waited = System.currentTimeMillis() - start
            if (waited > ms) {
                val seen = nodes().flatMap { texts(it) }.distinct().take(12).joinToString(" / ") { it.take(24) }
                throw RobotError("„$what“ fehlt. Zu sehen: $seen")
            }
            // Lange Listen zeigen nur, was gerade im Bild ist. Dann hilft Weiterblättern.
            if (scroll && waited > 1_500 && scrollLists()) delay(250) else delay(60)
        }
    }

    private fun scrollLists(): Boolean {
        val list = nodes().firstOrNull { it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange) } ?: return false
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
        if (range.value() < range.maxValue()) list.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, list.size.height * .6f)
        else list.config[SemanticsActions.ScrollToIndex].action?.invoke(0)
        return true
    }

    private fun matches(n: SemanticsNode, label: String, part: Boolean) = texts(n).any { if (part) label in it else it == label }

    /** Im Bild, oder durch Scrollen erreichbar? Was abgeschnitten ist, kann ein Mensch nicht antippen. */
    private fun reachable(n: SemanticsNode): Boolean {
        val seen = n.boundsInWindow
        if (seen.width >= n.size.width * .5f && seen.height >= n.size.height * .5f) return true
        return generateSequence(n.parent) { it.parent }.any { p ->
            listOfNotNull(p.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange), p.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)).any { it.maxValue() > 0f }
        }
    }

    suspend fun tap(label: String, part: Boolean = false) {
        fun test(n: SemanticsNode) = n.config.contains(SemanticsActions.OnClick) && matches(n, label, part)
        var n = find(label, 8_000, test = ::test)
        val end = System.currentTimeMillis() + 2_500
        // Auf langsamen Geräten dauert es einen Moment, bis ein Knopf hereingerutscht oder freigegeben ist.
        while (!reachable(n) || n.config.contains(SemanticsProperties.Disabled)) {
            if (System.currentTimeMillis() > end) throw RobotError(if (reachable(n)) "„$label“ ist gesperrt" else "„$label“ liegt außerhalb des Bildschirms")
            delay(80)
            n = find(label, 1_000, false, ::test)
        }
        n.config[SemanticsActions.OnClick].action?.invoke()
        delay(350)
    }

    /** Der Knopf ist da und lässt sich erreichen, wird aber nicht gedrückt. */
    suspend fun reach(label: String) {
        find(label, 4_000) { matches(it, label, false) && it.config.contains(SemanticsActions.OnClick) }
        until("„$label“ liegt außerhalb des Bildschirms", 3_000) { nodes().any { matches(it, label, false) && it.config.contains(SemanticsActions.OnClick) && reachable(it) } }
    }

    suspend fun see(label: String, ms: Long = 8_000) { find(label, ms) { matches(it, label, true) } }

    /** Ist die Startseite wirklich vorn? Beim Zurückgehen liegen kurz beide Seiten übereinander. */
    suspend fun atHome(): Boolean = runCatching { until("nicht auf der Startseite", 300) { nodes().let { l -> l.any { matches(it, "Nächster Tag", false) } && l.none { matches(it, "Zurück", false) } } } }.isSuccess

    /** Etwas darf nicht (mehr) zu sehen sein. */
    suspend fun gone(label: String, part: Boolean = true) = until("„$label“ ist noch zu sehen", 3_000) { nodes().none { matches(it, label, part) } }

    suspend fun locked(label: String) = until("„$label“ ist nicht gesperrt", 3_000) { nodes().any { matches(it, label, false) && it.config.contains(SemanticsProperties.Disabled) } }

    suspend fun write(label: String, text: String) {
        val n = find(label, 8_000) { it.config.contains(SemanticsActions.SetText) && matches(it, label, true) }
        n.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        delay(150)
    }

    private fun focused(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Focused) == true && n.config.contains(SemanticsActions.InsertTextAtCursor)

    /** Wartet, bis der Cursor in diesem Feld steht. */
    suspend fun cursor(label: String) {
        try {
            find(label, 4_000, false) { focused(it) && matches(it, label, true) }
        } catch (_: RobotError) {
            throw RobotError("Cursor nicht in „$label“, sondern in „${nodes().firstOrNull(::focused)?.let { texts(it).joinToString(" ") } ?: "keinem Feld"}“")
        }
        delay(80)
    }

    /** Tippt Zeichen für Zeichen dort, wo der Cursor gerade steht. So zeigt sich, ob er von selbst weiterspringt. */
    suspend fun keys(text: String, pause: Long = 90) = text.forEach { c ->
        find("Eingabefeld mit Cursor", 4_000, false, ::focused).config[SemanticsActions.InsertTextAtCursor].action?.invoke(AnnotatedString("$c"))
        if (pause > 0) delay(pause)
    }

    /** Was gerade in den Eingabefeldern steht, für Fehlermeldungen. */
    fun fields(): String = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.EditableText)?.text }.joinToString("/")

    /** Die Eingabetaste der Tastatur. */
    suspend fun enter() {
        find("Eingabefeld mit Cursor", 4_000, false, ::focused).config[SemanticsActions.OnImeAction].action?.invoke()
        delay(250)
    }

    /** Hebt der Rundgang die Stelle hervor, liegt sie im Bild, und verdeckt die Erklärung sie nicht? */
    suspend fun framed() {
        fun box(tag: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.let { Rect(it.positionInWindow, it.size.toSize()) }
        until("keine Stelle hervorgehoben") { box(Guide.FRAME) != null }
        delay(150)
        val frame = box(Guide.FRAME) ?: throw RobotError("keine Stelle hervorgehoben")
        val card = box(Guide.CARD) ?: throw RobotError("keine Erklärung")
        val screen = activity.window.decorView.let { Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) }
        val slack = 24 * activity.resources.displayMetrics.density
        if (frame.top < -slack || frame.bottom > screen.bottom + slack || frame.width < 30 || frame.height < 30) throw RobotError("Stelle liegt außerhalb: $frame")
        // Große Bereiche dürfen etwas verdeckt sein, bei Knöpfen und Zeilen darf nichts darüberliegen.
        val covered = if (frame.overlaps(card)) frame.intersect(card).height / frame.height else 0f
        if (covered > .5f) throw RobotError("Erklärung verdeckt ${(covered * 100).toInt()} % der Stelle")
    }

    private fun swipe(progress: Float) = BackEventCompat(progress * activity.window.decorView.width, activity.window.decorView.height / 2f, progress, BackEventCompat.EDGE_LEFT)

    /** Liegt der Finger noch auf? Nach einem Fehler muss er wieder weg, sonst hängt die App in der Vorschau fest. */
    var holding = false
        private set

    /** Vom Rand her zurückwischen und den Finger liegen lassen. */
    suspend fun hold(progress: Float) {
        holding = true
        activity.onBackPressedDispatcher.dispatchOnBackStarted(swipe(0f))
        for (i in 1..6) { delay(30); activity.onBackPressedDispatcher.dispatchOnBackProgressed(swipe(progress * i / 6)) }
        delay(250)
    }

    /** Den Finger zurück zum Rand schieben und loslassen: Es bleibt alles, wie es war. */
    suspend fun cancelSwipe() { holding = false; activity.onBackPressedDispatcher.dispatchOnBackCancelled(); delay(600) }

    /** Die Überschrift der Seite und ihr Abstand vom linken Rand. Beim Wischen liegen zwei Seiten übereinander, dann zählt die obere. */
    fun heading(text: String? = null): Pair<String, Float>? = nodes().filter { it.config.contains(SemanticsProperties.Heading) }
        .mapNotNull { n -> texts(n).firstOrNull()?.takeIf { it.isNotBlank() && (text == null || it == text) }?.let { it to n.positionInWindow.x } }
        .let { l -> if (text == null) l.firstOrNull() else l.maxByOrNull { it.second } }

    /** Was gerade wirklich auf dem Bildschirm steht, Pixel für Pixel. */
    suspend fun picture(): Bitmap {
        val v = activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val done = CompletableDeferred<Int>()
        PixelCopy.request(activity.window, bmp, { done.complete(it) }, Handler(Looper.getMainLooper()))
        if (done.await() != PixelCopy.SUCCESS) throw RobotError("kein Bild vom Bildschirm")
        return bmp
    }

    /** Wie viel Prozent weichen ab, wenn b gegenüber a um [shift] Pixel nach rechts verschoben ist? Kopf- und Fußleiste zählen nicht mit. */
    suspend fun differs(a: Bitmap, b: Bitmap, shift: Int): Double = withContext(Dispatchers.Default) {
        val d = activity.resources.displayMetrics.density
        var bad = 0
        var all = 0
        for (y in (60 * d).toInt() until a.height - (150 * d).toInt() step 3) for (x in shift + 2 until a.width step 3) {
            val p = a.getPixel(x - shift, y)
            val q = b.getPixel(x, y)
            all++
            if (abs(Color.red(p) - Color.red(q)) > 14 || abs(Color.green(p) - Color.green(q)) > 14 || abs(Color.blue(p) - Color.blue(q)) > 14) bad++
        }
        if (all == 0) 0.0 else 100.0 * bad / all
    }

    /**
     * Prüft das Zurückwischen auf der offenen Seite. Beim Halten muss sie unverändert zur Seite rücken, ohne dass die vorige durchscheint.
     * Nach dem Abbrechen ist alles wie vorher.
     */
    suspend fun swipeCheck(name: String) {
        val (title, x) = heading() ?: throw RobotError("$name: keine Überschrift")
        val before = picture()
        hold(.5f)
        val shift = ((heading(title)?.second ?: throw RobotError("$name: Seite verschwindet beim Halten")) - x).roundToInt()
        if (shift < before.width / 4 || shift > before.width * 3 / 4) throw RobotError("$name: Seite rückt um $shift von ${before.width} Pixeln")
        differs(before, picture(), shift).let { if (it > 1.5) throw RobotError("$name: vorige Seite scheint durch, %.1f %% weichen ab".format(it)) }
        cancelSwipe()
        if (heading(title)?.second != x) throw RobotError("$name: nach dem Abbrechen nicht zurück am Platz")
        differs(before, picture(), 0).let { if (it > 1.5) throw RobotError("$name: nach dem Abbrechen verändert, %.1f %% weichen ab".format(it)) }
    }

    suspend fun back() {
        holding = false
        activity.onBackPressedDispatcher.onBackPressed()
        delay(350)
    }

    suspend fun until(what: String, ms: Long = 6_000, test: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!test()) {
            if (System.currentTimeMillis() > end) throw RobotError(what)
            delay(60)
        }
    }

    /**
     * Texte im obersten Fenster, die abgeschnitten sind oder falsch umbrechen, und Felder, in die der Inhalt nicht passt.
     * Aufzählungen und zweizeilige Namen dürfen mit „…“ enden.
     */
    fun cramped(): List<String> {
        val top = windows().asReversed().map { roots(it) }.firstOrNull { it.isNotEmpty() } ?: return listOf("kein Fenster")
        val density = activity.resources.displayMetrics.density
        return top.flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }.mapNotNull { n ->
            val found = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(found)
            val l = found.firstOrNull() ?: return@mapNotNull null
            val input = l.layoutInput
            val text = input.text.text
            val width = l.multiParagraph.intrinsics.maxIntrinsicWidth
            when {
                n.config.contains(SemanticsActions.SetText) -> if (input.maxLines == 1 && text.isNotEmpty() && width + 32 * density > n.size.width) "Feld zu schmal: $text" else null
                splitsWord(l) && input.style.hyphens != Hyphens.Auto -> "bricht um: ${text.take(40)}"
                input.maxLines == 2 || ", " in text -> null
                l.multiParagraph.didExceedMaxLines || l.multiParagraph.height > l.size.height + 2 -> "abgeschnitten: ${text.take(40)}"
                else -> null
            }
        }.distinct()
    }
}
