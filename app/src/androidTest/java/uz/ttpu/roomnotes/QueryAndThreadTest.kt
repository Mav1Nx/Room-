package uz.ttpu.roomnotes

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.AppDatabase
import uz.ttpu.roomnotes.data.local.Note

@RunWith(AndroidJUnit4::class)
class QueryAndThreadTest : DbTestBase() {

    /**
     * Q6: plain SQLite's LIKE folds case for ASCII letters only. Android builds SQLite with ICU, so on the device
     * (API 37 emulator) LIKE also ignores case for Cyrillic — observed, not assumed. Sorting/ordering still differs.
     */
    @Test
    fun like_is_case_insensitive_for_latin_and_on_android_for_cyrillic_too() = runBlocking {
        val dao = db.noteDao()
        dao.insertAll(listOf("Salom", "Привет", "привет").map { Note(title = it) })

        val latin = dao.searchOnce("salom").map { it.title }
        val cyrillicLower = dao.searchOnce("привет").map { it.title }
        val cyrillicUpper = dao.searchOnce("Привет").map { it.title }
        println("Q6 LIKE 'salom' -> $latin | 'привет' -> $cyrillicLower | 'Привет' -> $cyrillicUpper")

        assertEquals(listOf("Salom"), latin)
        assertEquals(setOf("Привет", "привет"), cyrillicLower.toSet())
        assertEquals(setOf("Привет", "привет"), cyrillicUpper.toSet())
    }

    /** Q8: a blocking DAO call on the main thread is refused by Room. */
    @Test
    fun blocking_query_on_main_thread_throws() {
        val strictDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build() // no allowMainThreadQueries()
        var error: Throwable? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            error = runCatching { strictDb.noteDao().getAllBlocking() }.exceptionOrNull()
        }
        println("Q8 main thread -> ${error?.javaClass?.name}: ${error?.message}")
        assertEquals(IllegalStateException::class.java, error?.javaClass)
        strictDb.close()
    }

    /** Q8: with allowMainThreadQueries() the same call succeeds. */
    @Test
    fun allow_main_thread_queries_disables_the_check() {
        var size = -1
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            size = db.noteDao().getAllBlocking().size
        }
        assertEquals(0, size)
    }

    @Test
    fun suspend_query_can_be_called_from_the_main_dispatcher() {
        runBlocking(kotlinx.coroutines.Dispatchers.Main) {
            assertEquals(0, db.noteDao().getAll().size)
        }
    }
}
