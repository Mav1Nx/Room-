package uz.ttpu.roomnotes

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.Note
import java.time.Instant
import kotlin.system.measureTimeMillis

/** Q21: does the query planner use Index("created_at")? Seed 50,000 notes and ask SQLite. */
@RunWith(AndroidJUnit4::class)
class IndexPlanTest : DbTestBase() {

    private val sql = "SELECT * FROM note WHERE created_at > ?"

    private fun plan(): String = db.openHelper.readableDatabase
        .query("EXPLAIN QUERY PLAN $sql", arrayOf<Any>(0L)).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }.joinToString()
        }

    private fun time(after: Long): Long = measureTimeMillis {
        db.openHelper.readableDatabase.query(sql, arrayOf<Any>(after)).use { c -> while (c.moveToNext()) Unit }
    }

    @Test
    fun index_turns_scan_into_search() = runBlocking {
        val base = Instant.parse("2026-01-01T00:00:00Z")
        val notes = (0 until 50_000).map { Note(title = "Note $it", createdAt = base.plusSeconds(it.toLong())) }
        notes.chunked(5_000).forEach { db.noteDao().insertAll(it) }
        val cutoff = base.plusSeconds(49_900).toEpochMilli() // the newest 100 rows

        val withIndex = plan()
        val withIndexMs = (1..5).minOf { time(cutoff) }

        db.openHelper.writableDatabase.execSQL("DROP INDEX index_note_created_at")
        val withoutIndex = plan()
        val withoutIndexMs = (1..5).minOf { time(cutoff) }

        println("Q21 plan WITHOUT index -> $withoutIndex ($withoutIndexMs ms)")
        println("Q21 plan WITH index    -> $withIndex ($withIndexMs ms)")
        assertTrue(withIndex.startsWith("SEARCH") && withIndex.contains("index_note_created_at"))
        assertTrue(withoutIndex.startsWith("SCAN"))
    }
}
