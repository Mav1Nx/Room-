package uz.ttpu.roomnotes

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.Contact
import uz.ttpu.roomnotes.data.local.Address
import uz.ttpu.roomnotes.data.local.Note
import kotlin.time.Duration.Companion.milliseconds

/**
 * Q27: Room's Flow re-emits after writes to the tables it reads — and only those tables.
 * runBlocking (real time) instead of runTest: Room emits from its own threads.
 */
@RunWith(AndroidJUnit4::class)
class FlowTurbineTest : DbTestBase() {

    @Test
    fun emits_empty_then_the_inserted_note() = runBlocking {
        db.noteDao().observeAll().test {
            assertTrue(awaitItem().isEmpty())
            db.noteDao().insert(Note(title = "first"))
            assertEquals(listOf("first"), awaitItem().map { it.title })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun updating_a_note_emits_a_new_list() = runBlocking {
        val id = db.noteDao().insert(Note(title = "draft"))
        db.noteDao().observeAll().test {
            assertEquals(listOf("draft"), awaitItem().map { it.title })
            db.noteDao().update(db.noteDao().getById(id)!!.copy(title = "final"))
            assertEquals(listOf("final"), awaitItem().map { it.title })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun writing_to_another_table_does_not_emit() = runBlocking {
        db.noteDao().observeAll().test {
            awaitItem() // initial empty list
            db.contactDao().insert(Contact(name = "Aziz", address = Address("a", "b"), workAddress = Address("c", "d")))
            expectNoEvents()
            // give Room's invalidation tracker time to (not) fire
            delay(300.milliseconds)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
