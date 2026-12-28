package app.tealspoon.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Produkte
    @Query("SELECT * FROM product ORDER BY name COLLATE NOCASE") fun products(): Flow<List<Product>>
    @Query("SELECT * FROM product WHERE id = :id") suspend fun product(id: Long): Product?
    @Query("SELECT * FROM product WHERE barcode = :code") suspend fun productByBarcode(code: String): Product?
    @Query("SELECT * FROM product WHERE blsCode = :code LIMIT 1") suspend fun productByBls(code: String): Product?
    @Query("SELECT * FROM product WHERE source = 'OFF' AND barcode IS NOT NULL AND archived = 0 AND (checkedAt < :before OR aisle IS NULL OR hints IS NULL) ORDER BY checkedAt LIMIT :limit")
    suspend fun dueForCheck(before: Long, limit: Int): List<Product>
    @Insert suspend fun insert(p: Product): Long
    @Update suspend fun update(p: Product)
    @Delete suspend fun delete(p: Product)
    @Query("SELECT COUNT(*) FROM recipe_item WHERE productId = :id") suspend fun usesInRecipes(id: Long): Int

    // Rezepte
    @Transaction @Query("SELECT * FROM recipe ORDER BY name COLLATE NOCASE") fun recipes(): Flow<List<RecipeWithItems>>
    @Insert suspend fun insert(r: Recipe): Long
    @Update suspend fun update(r: Recipe)
    @Delete suspend fun delete(r: Recipe)
    @Query("SELECT * FROM recipe_item WHERE recipeId = :id") suspend fun itemsOf(id: Long): List<RecipeItem>
    @Query("UPDATE recipe_item SET amount = :amount WHERE id = :id") suspend fun setAmount(id: Long, amount: Double)
    @Insert suspend fun insert(i: RecipeItem): Long
    @Update suspend fun update(i: RecipeItem)
    @Delete suspend fun delete(i: RecipeItem)
    @Query("DELETE FROM recipe_item WHERE recipeId = :id") suspend fun deleteItemsOf(id: Long)

    // Tagebuch
    @Query("SELECT * FROM diary ORDER BY day, meal, createdAt") fun diary(): Flow<List<DiaryEntry>>
    @Insert suspend fun insert(e: DiaryEntry): Long
    @Update suspend fun update(e: DiaryEntry)
    @Delete suspend fun delete(e: DiaryEntry)

    // Körper
    @Query("SELECT * FROM weight ORDER BY day") fun weights(): Flow<List<WeightEntry>>
    @Upsert suspend fun upsert(w: WeightEntry)
    @Delete suspend fun delete(w: WeightEntry)
    @Query("SELECT * FROM profile WHERE id = 1") fun profile(): Flow<Profile?>
    @Upsert suspend fun upsert(p: Profile)

    // Sport
    @Query("SELECT * FROM sport_day ORDER BY day") fun sportDays(): Flow<List<SportDay>>
    @Query("SELECT * FROM sport_day WHERE day = :day") suspend fun sportDay(day: Long): SportDay?
    @Upsert suspend fun upsert(d: SportDay)
    @Query("SELECT * FROM sport_entry ORDER BY day, id") fun sportEntries(): Flow<List<SportEntry>>
    @Insert suspend fun insert(e: SportEntry): Long
    @Update suspend fun update(e: SportEntry)
    @Delete suspend fun delete(e: SportEntry)

    // Erfolge und Zähler
    @Query("SELECT * FROM unlocked") fun unlocked(): Flow<List<Unlocked>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(u: Unlocked): Long
    @Query("SELECT * FROM counter") fun counters(): Flow<List<Counter>>
    @Query("SELECT value FROM counter WHERE name = :name") suspend fun counter(name: String): Int?
    @Upsert suspend fun upsert(c: Counter)

    // Alles auf einmal, für das Backup
    @Query("SELECT * FROM product") suspend fun allProducts(): List<Product>
    @Query("SELECT * FROM recipe") suspend fun allRecipes(): List<Recipe>
    @Query("SELECT * FROM recipe_item") suspend fun allItems(): List<RecipeItem>
    @Query("SELECT * FROM diary ORDER BY day, meal, createdAt") suspend fun allDiary(): List<DiaryEntry>
    @Query("SELECT * FROM weight") suspend fun allWeights(): List<WeightEntry>
    @Query("SELECT * FROM sport_day") suspend fun allSportDays(): List<SportDay>
    @Query("SELECT * FROM sport_entry") suspend fun allSportEntries(): List<SportEntry>
    @Query("SELECT * FROM unlocked") suspend fun allUnlocked(): List<Unlocked>
    @Query("SELECT * FROM counter") suspend fun allCounters(): List<Counter>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun profileNow(): Profile?

    @Insert suspend fun insertProducts(x: List<Product>)
    @Insert suspend fun insertRecipes(x: List<Recipe>)
    @Insert suspend fun insertItems(x: List<RecipeItem>)
    @Insert suspend fun insertDiary(x: List<DiaryEntry>)
    @Insert suspend fun insertWeights(x: List<WeightEntry>)
    @Insert suspend fun insertSportDays(x: List<SportDay>)
    @Insert suspend fun insertSportEntries(x: List<SportEntry>)
    @Insert suspend fun insertUnlocked(x: List<Unlocked>)
    @Insert suspend fun insertCounters(x: List<Counter>)
    @Query("DELETE FROM product") suspend fun clearProducts()
    @Query("DELETE FROM recipe") suspend fun clearRecipes()
    @Query("DELETE FROM recipe_item") suspend fun clearItems()
    @Query("DELETE FROM diary") suspend fun clearDiary()
    @Query("DELETE FROM weight") suspend fun clearWeights()
    @Query("DELETE FROM sport_day") suspend fun clearSportDays()
    @Query("DELETE FROM sport_entry") suspend fun clearSportEntries()
    @Query("DELETE FROM profile") suspend fun clearProfile()
    @Query("DELETE FROM unlocked") suspend fun clearUnlocked()
    @Query("DELETE FROM counter") suspend fun clearCounters()
}

@Database(
    entities = [
        Product::class, Recipe::class, RecipeItem::class, DiaryEntry::class, WeightEntry::class,
        SportDay::class, SportEntry::class, Profile::class, Unlocked::class, Counter::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        fun open(context: Context, name: String = "tealspoon.db"): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, name).addMigrations(TO_2, TO_3, TO_4, TO_5).build()

        /** Version 5: Zubereitungsschritte im Rezept. */
        val TO_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `recipe` ADD COLUMN `steps` TEXT NOT NULL DEFAULT ''")
        }

        /** Version 4: Hinweise und eigener Begriff für die Angebotssuche. */
        val TO_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = listOf("hints", "offerTerm").forEach { db.execSQL("ALTER TABLE `product` ADD COLUMN `$it` TEXT") }
        }

        /** Version 3: Taillenumfang. */
        val TO_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `profile` ADD COLUMN `waistCm` REAL")
        }

        /** Version 2: Essensplan, Abteilungen, Einrichtung und Nachfrage. Vorhandene Daten bleiben unverändert. */
        val TO_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `diary` ADD COLUMN `planned` INTEGER NOT NULL DEFAULT 0")
                listOf("satFat", "sugar", "fiber", "salt").forEach { db.execSQL("ALTER TABLE `diary` ADD COLUMN `$it` REAL") }
                db.execSQL("ALTER TABLE `product` ADD COLUMN `aisle` TEXT")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `setupDone` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `confirmedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `checkWeeks` INTEGER NOT NULL DEFAULT 3")
            }
        }
    }
}
