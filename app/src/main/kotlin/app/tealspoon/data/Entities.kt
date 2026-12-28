package app.tealspoon.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import app.tealspoon.core.Aisle
import app.tealspoon.core.Goal
import app.tealspoon.core.Intake
import app.tealspoon.core.Nutrient
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Pal
import app.tealspoon.core.Sex
import kotlinx.serialization.Serializable

/** Woher ein Produkt stammt. */
object Source {
    const val OFF = "OFF" // Open Food Facts, per Barcode
    const val BLS = "BLS" // Bundeslebensmittelschlüssel
    const val OWN = "OWN" // selbst angelegt
}

@Serializable
@Entity(tableName = "product", indices = [Index(value = ["barcode"], unique = true)])
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val barcode: String? = null,
    val blsCode: String? = null,
    val name: String,
    val brand: String = "",
    val packaging: String = "",
    val unit: String = "g",
    @Embedded val nutrition: Nutrition,
    val servingSize: Double? = null,
    val imageUrl: String? = null,
    val imageFile: String? = null,
    val edited: Boolean = false,
    /** Werte aus der Datenbank beim letzten Abgleich. Nur dagegen wird auf Änderungen geprüft. */
    val baseline: String? = null,
    /** Neue Werte aus der Datenbank, die noch geprüft werden sollen. */
    val pending: String? = null,
    val checkedAt: Long = 0,
    val createdAt: Long = 0,
    /** Gelöscht, aber noch in einem Rezept verwendet. */
    val archived: Boolean = false,
    /** Abteilung für die Einkaufsliste, Name aus [Aisle]. */
    val aisle: String? = null,
    /** Bezeichnung und Kategorien von Open Food Facts, das Genaueste zuerst, getrennt mit |. Für die Angebotssuche. */
    val hints: String? = null,
    /** Eigener Suchbegriff für Angebote. */
    val offerTerm: String? = null,
) {
    val hintList: List<String> get() = hints?.split('|')?.filter { it.isNotEmpty() }.orEmpty()
    val shelf: Aisle get() = Aisle.byName(aisle) ?: blsCode?.let { Aisle.ofBls(it, name) } ?: Aisle.OTHER
}

@Serializable
@Entity(tableName = "recipe")
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val portions: Int = 2,
    val cookedWeight: Double? = null,
    val createdAt: Long = 0,
    /** Zubereitung, jede Zeile ist ein Schritt. Freiwillig. */
    val steps: String = "",
) {
    val stepList: List<String> get() = steps.lines().map { it.trim() }.filter { it.isNotEmpty() }
}

@Serializable
@Entity(tableName = "recipe_item", indices = [Index("recipeId"), Index("productId")])
data class RecipeItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val productId: Long,
    /** 0 heißt: gesammelt, die Menge fehlt noch. */
    val amount: Double,
)

data class RecipeWithItems(
    @Embedded val recipe: Recipe,
    @Relation(parentColumn = "id", entityColumn = "recipeId") val items: List<RecipeItem>,
)

/** Die Nährwerte werden beim Eintragen festgehalten. Spätere Änderungen am Produkt verändern alte Tage nicht. */
@Serializable
@Entity(tableName = "diary", indices = [Index("day")])
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val meal: Int,
    val productId: Long? = null,
    val recipeId: Long? = null,
    val name: String,
    val amount: Double,
    val unit: String,
    val kcal: Double,
    val protein: Double,
    val fat: Double = 0.0,
    val carbs: Double = 0.0,
    val createdAt: Long = 0,
    /** Geplant und noch nicht als gegessen abgehakt. Zählt bis dahin nirgends mit. */
    val planned: Boolean = false,
    val satFat: Double? = null,
    val sugar: Double? = null,
    val fiber: Double? = null,
    val salt: Double? = null,
) {
    /** Nur Name und Kalorien, ohne Produkt und Menge. */
    val quick: Boolean get() = unit == QUICK

    /** Dasselbe Essen hat denselben Schlüssel, egal wann es eingetragen wurde. */
    val habitKey: String get() = productId?.let { "p$it" } ?: recipeId?.let { "r$it" } ?: "q$name"

    fun item() = Intake.Item(
        name, kcal,
        // Beim Schnelleintrag ist außer den Kalorien nichts bekannt, null ist dann ehrlicher als 0 g.
        if (quick) mapOf(Nutrient.PROTEIN to protein.takeIf { it > 0 }) else mapOf(
            Nutrient.PROTEIN to protein, Nutrient.FAT to fat, Nutrient.CARBS to carbs,
            Nutrient.SAT_FAT to satFat, Nutrient.SUGAR to sugar, Nutrient.FIBER to fiber, Nutrient.SALT to salt,
        ),
    )

    companion object { const val QUICK = "" }
}

@Serializable
@Entity(tableName = "weight")
data class WeightEntry(@PrimaryKey val day: Long, val kg: Double)

object SportAnswer {
    const val YES = "YES"
    const val NO = "NO"
    const val LATER = "LATER"
}

@Serializable
@Entity(tableName = "sport_day")
data class SportDay(@PrimaryKey val day: Long, val answer: String)

@Serializable
@Entity(tableName = "sport_entry", indices = [Index("day")])
data class SportEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val code: String,
    val name: String,
    val minutes: Int,
    val kcal: Double,
    /** true: aus MET-Wert und Gewicht geschätzt, false: selbst eingetragen (zum Beispiel von der Uhr). */
    val estimated: Boolean,
)

@Serializable
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 1,
    val sex: Sex? = null,
    val birthDay: Long? = null,
    val heightCm: Double? = null,
    val bodyFat: Double? = null,
    val pal: Pal = Pal.SITTING,
    val goal: Goal = Goal.KEEP,
    val targetKg: Double? = null,
    val proteinFactor: Double? = null,
    val addSport: Boolean = true,
    /** Die Einrichtung beim ersten Start ist abgeschlossen oder übersprungen. */
    val setupDone: Boolean = false,
    /** Tag, an dem die Angaben zuletzt bestätigt wurden, und Abstand bis zur nächsten Nachfrage. */
    val confirmedAt: Long = 0,
    val checkWeeks: Int = 3,
    /** Taillenumfang, freiwillig. Ergänzt den BMI. */
    val waistCm: Double? = null,
)

@Serializable
@Entity(tableName = "unlocked")
data class Unlocked(@PrimaryKey val id: String, val at: Long)

/** Kleine Zähler, zum Beispiel wie oft ein Backup gespeichert wurde. */
@Serializable
@Entity(tableName = "counter")
data class Counter(@PrimaryKey val name: String, val value: Int) {
    companion object {
        const val REVIEWED = "reviewed"
        const val BACKUPS = "backups"
        const val PLANNED = "planned"
        const val PLANNED_EATEN = "plannedEaten"
        const val LISTS = "lists"
        const val CONFIRMED = "confirmed"
    }
}
