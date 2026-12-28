package app.tealspoon

import app.tealspoon.core.BackupRule
import app.tealspoon.core.Habits
import app.tealspoon.core.Habits.Eaten
import app.tealspoon.core.SportTime
import org.junit.Assert.*
import org.junit.Test

class HabitsTest {
    @Test fun sameMealComesFirst() {
        val l = List(3) { Eaten("skyr", 100L - it, 0, 200.0, "g") } + List(5) { Eaten("nudeln", 100L - it, 2, 120.0, "g") }
        assertEquals(listOf("skyr", "nudeln"), Habits.of(l, 100, 0).map { it.key })
        assertEquals(listOf("nudeln", "skyr"), Habits.of(l, 100, 2).map { it.key })
        assertEquals(listOf("nudeln", "skyr"), Habits.of(l, 100, null).map { it.key })
    }

    @Test fun lastAmountOfThisMeal() {
        val l = listOf(Eaten("milch", 90, 0, 200.0, "ml"), Eaten("milch", 95, 0, 250.0, "ml"), Eaten("milch", 99, 3, 30.0, "ml"))
        assertEquals(250.0, Habits.of(l, 100, 0).single().amount, 0.0)
        assertEquals(30.0, Habits.of(l, 100, 3).single().amount, 0.0)
        // In dieser Mahlzeit noch nie: dann die letzte überhaupt.
        assertEquals(30.0, Habits.of(l, 100, 1).single().amount, 0.0)
    }

    @Test fun oldAndFutureDoNotCount() {
        val l = listOf(Eaten("alt", 100 - Habits.DAYS - 1L, 0, 1.0, "g"), Eaten("morgen", 101, 0, 1.0, "g"), Eaten("heute", 100, 0, 1.0, "g"))
        assertEquals(listOf("heute"), Habits.of(l, 100, 0).map { it.key })
        assertTrue(Habits.often(Habits.of(l, 100, 0)).isEmpty())
        // Neues überholt Altes bei gleicher Häufigkeit.
        val two = listOf(Eaten("frueher", 20, 0, 1.0, "g"), Eaten("frueher", 21, 0, 1.0, "g"), Eaten("jetzt", 99, 0, 1.0, "g"), Eaten("jetzt", 98, 0, 1.0, "g"))
        assertEquals(listOf("jetzt", "frueher"), Habits.often(Habits.of(two, 100, 0)).map { it.key })
    }

    @Test fun oftenIsShort() {
        val l = (1..9).flatMap { k -> List(2) { Eaten("k$k", 100L - it, 0, 1.0, "g") } }
        assertEquals(6, Habits.often(Habits.of(l, 100, 0)).size)
    }

    @Test fun reminderComesInTheEvening() {
        fun at(h: Int, m: Int) = SportTime.reminder(java.time.LocalDateTime.of(2026, 12, 28, h, m))?.toLocalTime()?.toString()
        assertEquals("20:00", at(0, 10)); assertEquals("20:00", at(9, 0)); assertEquals("20:00", at(19, 29))
        assertEquals("21:30", at(19, 30)); assertEquals("22:30", at(20, 30)); assertEquals("22:30", at(21, 15)); assertEquals("22:30", at(22, 0))
        assertNull(at(22, 1)); assertNull(at(23, 30))
    }

    private val day = 86_400_000L
    private val now = 1_000 * day

    @Test fun backupReminder() {
        fun due(last: Long, first: Long?, auto: Boolean = false, failed: Boolean = false, hidden: Long = 0) = BackupRule.due(now, last, first, auto, failed, hidden)
        assertFalse("nichts eingetragen", due(0, null))
        assertFalse("erst eine Woche dabei", due(0, now - 7 * day))
        assertTrue("nie gesichert", due(0, now - 15 * day))
        assertFalse("vor zehn Tagen gesichert", due(now - 10 * day, now - 100 * day))
        assertTrue("vor über einem Monat gesichert", due(now - 31 * day, now - 100 * day))
        assertFalse("auf später verschoben", due(0, now - 15 * day, hidden = now + day))
        assertFalse("automatisch, nichts geändert", due(now - 40 * day, now - 100 * day, auto = true))
        assertFalse("automatisch, gestern gescheitert", due(now - 2 * day, now - 100 * day, auto = true, failed = true))
        assertTrue("automatisch, seit über einer Woche gescheitert", due(now - 8 * day, now - 100 * day, auto = true, failed = true))
    }

    @Test fun backupPlace() {
        assertEquals("Google Drive", BackupRule.cloud("com.google.android.apps.docs.storage"))
        assertEquals("OneDrive", BackupRule.cloud("com.microsoft.skydrive.content.StorageAccessProvider"))
        assertEquals("Nextcloud", BackupRule.cloud("org.nextcloud.documents"))
        assertNull(BackupRule.cloud("com.android.externalstorage.documents"))
        assertNull(BackupRule.cloud("com.android.providers.downloads.documents"))
        assertNull(BackupRule.cloud(null)); assertNull(BackupRule.cloud(""))
    }
}
