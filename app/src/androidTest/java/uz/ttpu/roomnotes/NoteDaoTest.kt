package uz.ttpu.roomnotes

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.Note
import java.time.Instant
import kotlin.test.assertFailsWith

/** Q4 + Q26: DAO return values and the basic operations. */
@RunWith(AndroidJUnit4::class)
class NoteDaoTest : DbTestBase() {

    private val dao get() = db.noteDao()
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Test
    fun return_values_of_insert_update_delete() = runTest {
        val id = dao.insert(Note(title = "A", createdAt = t0))
        val ids = dao.insertAll(listOf(Note(title = "B", createdAt = t0), Note(title = "C", createdAt = t0)))
        val updated = dao.update(dao.getById(id)!!.copy(title = "A2"))
        val updatedMissing = dao.update(Note(id = 999, title = "ghost", createdAt = t0))
        val deleted = dao.delete(dao.getById(ids[0])!!)
        val deletedMissing = dao.deleteById(999)

        println("Q4 insert -> $id, insertAll -> $ids, update -> $updated, update(missing) -> $updatedMissing, " +
            "delete -> $deleted, deleteById(missing) -> $deletedMissing")
        assertEquals(1L, id)
        assertEquals(listOf(2L, 3L), ids)
        assertEquals(1, updated)
        assertEquals(0, updatedMissing)
        assertEquals(1, deleted)
        assertEquals(0, deletedMissing)
    }

    @Test
    fun insert_with_duplicate_primary_key_throws() = runTest {
        dao.insert(Note(id = 7, title = "first", createdAt = t0))
        val e = assertFailsWith<SQLiteConstraintException> {
            dao.insert(Note(id = 7, title = "second", createdAt = t0))
        }
        println("Q4 duplicate primary key -> ${e::class.java.name}: ${e.message}")
    }

    @Test
    fun insert_and_read() = runTest {
        val id = dao.insert(Note(title = "Salom", content = "dunyo", createdAt = t0, labels = listOf("a, b")))
        val read = dao.getById(id)!!
        assertEquals("Salom", read.title)
        assertEquals(listOf("a, b"), read.labels)
        assertEquals(t0, read.createdAt)
    }

    @Test
    fun update_changes_the_row() = runTest {
        val id = dao.insert(Note(title = "old", createdAt = t0))
        dao.update(dao.getById(id)!!.copy(title = "new", pinned = true))
        val read = dao.getById(id)!!
        assertEquals("new", read.title)
        assertTrue(read.pinned)
    }

    @Test
    fun delete_removes_the_row() = runTest {
        val id = dao.insert(Note(title = "x", createdAt = t0))
        dao.deleteById(id)
        assertNull(dao.getById(id))
        assertEquals(0, dao.count())
    }

    @Test
    fun observe_all_is_ordered_newest_first() = runTest {
        dao.insert(Note(title = "old", createdAt = t0))
        dao.insert(Note(title = "new", createdAt = t0.plusSeconds(60)))
        dao.insert(Note(title = "mid", createdAt = t0.plusSeconds(30)))
        assertEquals(listOf("new", "mid", "old"), dao.observeAll().first().map { it.title })
    }

    @Test
    fun search_finds_substring_in_title() = runTest {
        dao.insertAll(listOf("Shopping list", "Trip", "Shop hours").map { Note(title = it, createdAt = t0) })
        assertEquals(setOf("Shopping list", "Shop hours"), dao.searchOnce("Shop").map { it.title }.toSet())
    }

    @Test
    fun created_after_filters_by_timestamp() = runTest {
        dao.insert(Note(title = "before", createdAt = t0))
        dao.insert(Note(title = "after", createdAt = t0.plusSeconds(120)))
        assertEquals(listOf("after"), dao.createdAfter(t0.plusSeconds(60)).map { it.title })
    }

    @Test
    fun upsert_inserts_then_updates() = runTest {
        val id = dao.upsert(Note(title = "v1", createdAt = t0))
        val second = dao.upsert(dao.getById(id)!!.copy(title = "v2"))
        println("Q26 upsert -> insert returned $id, update returned $second")
        assertEquals("v2", dao.getById(id)!!.title)
        assertEquals(1, dao.count())
    }
}
