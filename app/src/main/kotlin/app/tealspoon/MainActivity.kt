package app.tealspoon

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.tealspoon.core.Achievement
import app.tealspoon.data.Notify
import app.tealspoon.data.Open
import app.tealspoon.ui.AchievementsScreen
import app.tealspoon.ui.AmountsScreen
import app.tealspoon.ui.BodyScreen
import app.tealspoon.ui.C
import app.tealspoon.ui.CollectScreen
import app.tealspoon.ui.Corner
import app.tealspoon.ui.EditProductScreen
import app.tealspoon.ui.GuideOverlay
import app.tealspoon.ui.HelpScreen
import app.tealspoon.ui.I
import app.tealspoon.ui.IncomingRecipe
import app.tealspoon.ui.LicensesScreen
import app.tealspoon.ui.LocalSpots
import app.tealspoon.ui.NutrientScreen
import app.tealspoon.ui.PickScreen
import app.tealspoon.ui.ProductScreen
import app.tealspoon.ui.ProductsScreen
import app.tealspoon.ui.RecipeScreen
import app.tealspoon.ui.RecipesScreen
import app.tealspoon.ui.ReviewScreen
import app.tealspoon.ui.ScanScreen
import app.tealspoon.ui.ScienceScreen
import app.tealspoon.ui.SeriesScreen
import app.tealspoon.ui.SettingsScreen
import app.tealspoon.ui.SetupScreen
import app.tealspoon.ui.ShoppingScreen
import app.tealspoon.ui.SportQuestion
import app.tealspoon.ui.Spots
import app.tealspoon.ui.T
import app.tealspoon.ui.TealspoonTheme
import app.tealspoon.ui.TodayScreen
import app.tealspoon.ui.Txt
import app.tealspoon.ui.spot
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()

    /** Die App ist deutsch und dunkel. Damit passen auch Kalender, Systemtexte und Leisten, wenn das Gerät anders eingestellt ist. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply { setLocale(Locale.GERMANY); uiMode = Configuration.UI_MODE_NIGHT_YES })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) follow(intent)
        setContent { TealspoonTheme { Root(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        follow(intent)
    }

    /** Folgt einer angetippten Benachrichtigung. Aus der App-Übersicht heraus kommt derselbe Aufruf noch einmal, der zählt nicht. */
    private fun follow(intent: Intent?) {
        if (intent == null || (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        val file = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        // Ein geteiltes Rezept. Andere Apps reichen Dateien nur über content: weiter, alles andere bleibt zu.
        if (file != null) {
            if (file.scheme == "content") vm.receive(file)
            return
        }
        val target = intent.getStringExtra(Open.EXTRA) ?: return
        NotificationManagerCompat.from(this).cancel(if (target == Open.REVIEW) Notify.REVIEW_ID else Notify.SPORT_ID)
        DebugTools.log("Benachrichtigung geöffnet: $target")
        vm.open.value = target
    }

    /** Die App zeigt immer zuerst heute: nach Mitternacht, oder wenn sie länger als 15 Minuten im Hintergrund war. */
    private var leftOn = today()
    private var leftAt = 0L
    override fun onStop() { super.onStop(); leftOn = today(); leftAt = SystemClock.elapsedRealtime() }
    override fun onStart() { super.onStart(); vm.lookForUpdate(); if (today() != leftOn || leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 900_000) vm.showToday() }
}

private val tabs = listOf("today", "products", "recipes", "body")

@Composable
internal fun Root(vm: MainVm) {
    LaunchedEffect(Unit) { DebugTools.started() }
    // Im Querformat liegen Systemleiste und Kameraloch an der Seite.
    val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
    val setup by vm.setup.collectAsStateWithLifecycle()
    if (setup) {
        Box(Modifier.fillMaxSize().background(C.Ground).windowInsetsPadding(sides).statusBarsPadding().navigationBarsPadding()) { SetupScreen(vm) }
        return
    }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore('/')?.substringBefore('?') ?: "today"

    fun go(to: String) {
        if (to.substringBefore('/') in tabs) nav.navigate(to) { popUpTo("today") { inclusive = to == "today" }; launchSingleTop = true }
        else nav.navigate(to) { launchSingleTop = true }
    }
    val spots = remember { Spots() }
    val guide by vm.guide.collectAsStateWithLifecycle()

    /** Vom Scanner weiter: der Scanner selbst soll beim Zurückgehen nicht wieder auftauchen. */
    fun fromScan(to: String) = nav.navigate(to) { popUpTo("scan") { inclusive = true } }
    fun back() { if (!nav.popBackStack()) nav.navigate("today") }

    val open by vm.open.collectAsStateWithLifecycle()
    LaunchedEffect(open) {
        when (open) {
            Open.SPORT, Open.SPORT_YES -> { vm.showToday(); go("today") }
            Open.REVIEW -> { vm.productFilter.value = 1; go("products"); vm.open.value = null }
        }
    }

    CompositionLocalProvider(LocalSpots provides spots) { Box(Modifier.fillMaxSize().background(C.Ground)) {
        if (open == Open.SPORT || open == Open.SPORT_YES) SportQuestion(vm, direct = open == Open.SPORT_YES) { vm.open.value = null }
        // Während des Rundgangs lesen Vorleseprogramme nur die Erklärung vor, nicht die Seite dahinter.
        Column(Modifier.fillMaxSize().then(if (guide != null) Modifier.clearAndSetSemantics {} else Modifier).windowInsetsPadding(sides).statusBarsPadding()) {
            Box(Modifier.weight(1f).then(if (route in tabs) Modifier else Modifier.navigationBarsPadding())) { Routes(vm, nav, ::go, ::fromScan, ::back) }
            NewAchievement(vm, if (route in tabs) Modifier else Modifier.navigationBarsPadding()) { go("achievements") }
            if (route in tabs) NavBar(route) { if (it == "today") vm.showToday(); go(it) }
        }
        guide?.let { GuideOverlay(vm, spots, it, route, ::go) }
        IncomingRecipe(vm, ::go)
    } }
}

private const val BACK_MS = 220

/** Jede Seite hat ihren eigenen Hintergrund und am linken Rand einen Schatten, der erst beim Zurückwischen ins Bild kommt. */
private fun NavGraphBuilder.page(route: String, arguments: List<NamedNavArgument> = emptyList(), content: @Composable (NavBackStackEntry) -> Unit) =
    composable(route, arguments) { entry ->
        Box(
            Modifier.fillMaxSize().drawBehind {
                val w = 20.dp.toPx()
                drawRect(Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, C.Shade), -w, 0f), Offset(-w, 0f), Size(w, size.height))
            }.background(C.Ground),
        ) { content(entry) }
    }

@Composable
private fun Routes(vm: MainVm, nav: NavHostController, go: (String) -> Unit, fromScan: (String) -> Unit, back: () -> Unit) {
    val long = navArgument("id") { type = NavType.LongType }
    NavHost(
        nav, startDestination = "today",
        enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
        // Beim Zurückwischen folgt die Seite dem Finger nach rechts, und darunter wird die vorige heller. Ohne das lägen beide lesbar übereinander.
        popEnterTransition = { fadeIn(tween(BACK_MS, easing = LinearEasing), initialAlpha = .3f) },
        popExitTransition = { slideOutHorizontally(tween(BACK_MS, easing = LinearEasing)) { it } },
    ) {
        page("today") { TodayScreen(vm, go) }
        page("products") { ProductsScreen(vm, go) }
        page("recipes") { RecipesScreen(vm, go) }
        page("body/{tab}", listOf(navArgument("tab") { type = NavType.IntType })) { BodyScreen(vm, it.arguments?.getInt("tab") ?: 0, go) }
        page("scan") { ScanScreen(vm, back, fromScan) }
        page("product/{id}", listOf(long)) { ProductScreen(vm, it.arguments!!.getLong("id"), back, go) }
        page("review/{id}", listOf(long)) { ReviewScreen(vm, it.arguments!!.getLong("id"), back) }
        page("recipe/{id}", listOf(long)) { RecipeScreen(vm, it.arguments!!.getLong("id"), back, go) }
        page(
            "edit/{id}?barcode={barcode}&name={name}&recipe={recipe}",
            listOf(long, navArgument("barcode") { nullable = true; defaultValue = null }, navArgument("name") { nullable = true; defaultValue = null }, navArgument("recipe") { type = NavType.LongType; defaultValue = 0L }),
        ) { EditProductScreen(vm, it.arguments!!.getLong("id"), it.arguments?.getString("barcode"), it.arguments?.getString("name").orEmpty(), it.arguments!!.getLong("recipe"), back, go) }
        page("collect/{id}", listOf(long)) { CollectScreen(vm, it.arguments!!.getLong("id"), back, go) }
        page("series/{id}", listOf(long)) { e ->
            val id = e.arguments!!.getLong("id")
            SeriesScreen(vm, id, back, go) { nav.navigate("amounts/$id") { popUpTo("series/{id}") { inclusive = true } } }
        }
        page("amounts/{id}", listOf(long)) { AmountsScreen(vm, it.arguments!!.getLong("id"), back) { if (!nav.popBackStack("recipe/{id}", false)) back() } }
        page(
            "pick/{target}/{a}/{b}",
            listOf(navArgument("target") { type = NavType.StringType }, navArgument("a") { type = NavType.LongType }, navArgument("b") { type = NavType.IntType }),
        ) { PickScreen(vm, it.arguments!!.getString("target")!!, it.arguments!!.getLong("a"), it.arguments!!.getInt("b"), back, go) }
        page("help?topic={topic}", listOf(navArgument("topic") { nullable = true; defaultValue = null })) { HelpScreen(vm, it.arguments?.getString("topic"), back, go) }
        page("achievements") { AchievementsScreen(vm, back) }
        page("settings") { SettingsScreen(vm, back, go) }
        page("science") { ScienceScreen(vm, back) }
        page("nutrients") { NutrientScreen(vm, back) }
        page("licenses") { LicensesScreen(back) }
        page("shopping/{range}", listOf(navArgument("range") { type = NavType.IntType })) { ShoppingScreen(vm, it.arguments!!.getInt("range"), back, go) }
    }
}

@Composable
private fun NavBar(route: String, go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(C.Surface).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        NavItem("Heute", I.Today, route == "today") { go("today") }
        NavItem("Produkte", I.Box, route == "products") { go("products") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.spot("scan").size(60.dp).clip(CircleShape).background(C.Teal).clickable(role = Role.Button) { go("scan") }.semantics { contentDescription = "Produkt scannen" }, contentAlignment = Alignment.Center) {
                Icon(I.Code, null, tint = C.Ink, modifier = Modifier.size(30.dp))
            }
        }
        NavItem("Rezepte", I.Pot, route == "recipes") { go("recipes") }
        NavItem("Körper", I.Person, route == "body") { go("body/0") }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val color = if (on) C.Teal else C.Soft
    Column(
        Modifier.weight(1f).clip(Corner).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        // Alle Beschriftungen gleich groß, auch bei großer Schrift.
        val size = with(LocalDensity.current) { minOf(T.small.fontSize.toPx(), 15.dp.toPx()).toSp() }
        Txt(label, T.small.copy(fontSize = size), color, maxLines = 1, fit = true)
    }
}

/** Kurzer Hinweis über der Leiste. Er schiebt den Inhalt hoch und verdeckt keine Knöpfe. */
@Composable
private fun NewAchievement(vm: MainVm, modifier: Modifier, open: () -> Unit) {
    var shown by remember { mutableStateOf<List<Achievement>>(emptyList()) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.newAchievements.collect { list ->
            vm.guide.first { it == null }  // Erst den Rundgang in Ruhe zu Ende führen.
            shown = list
            visible = true
            delay(4_500)
            visible = false
            delay(400)
        }
    }
    AnimatedVisibility(visible, Modifier.fillMaxWidth()) {
        val first = shown.firstOrNull() ?: return@AnimatedVisibility
        Row(
            modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(Corner).background(C.Leaf).clickable { visible = false; open() }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(I.Trophy, null, tint = C.Ink, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Txt(if (shown.size == 1) "Erfolg: ${first.title}" else "${shown.size} neue Erfolge", T.strong, C.Ink)
                Txt(if (shown.size == 1) first.text else shown.joinToString(", ") { it.title }, T.small, C.Ink, maxLines = 1)
            }
        }
    }
}
