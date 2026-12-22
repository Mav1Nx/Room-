package uz.ttpu.roomnotes

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.Address
import uz.ttpu.roomnotes.data.local.Checklist
import uz.ttpu.roomnotes.data.local.Contact
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.local.NoteTagCrossRef
import uz.ttpu.roomnotes.data.local.Notebook
import uz.ttpu.roomnotes.data.local.Tag
import kotlin.test.assertFailsWith

@RunWith(AndroidJUnit4::class)
class RelationsAndConstraintsTest : DbTestBase() {

    private val notebooks get() = db.notebookDao()
    private val notes get() = db.noteDao()

    /** Q16 */
    @Test
    fun notebook_with_notes_relation() = runTest {
        val work = notebooks.insert(Notebook(name = "Work"))
        notes.insert(Note(title = "Report", notebookId = work))
        notes.insert(Note(title = "Meeting", notebookId = work))

        val result = notebooks.observeNotebooksWithNotes().first().single { it.notebook.id == work }
        assertEquals(setOf("Report", "Meeting"), result.notes.map { it.title }.toSet())
    }

    /** Q18: CASCADE */
    @Test
    fun deleting_a_notebook_deletes_its_notes() = runTest {
        val work = notebooks.insert(Notebook(name = "Work"))
        notes.insert(Note(title = "Report", notebookId = work))

        notebooks.delete(Notebook(id = work, name = "Work"))

        assertEquals(0, notes.count())
    }

    /** Q18: foreign key to a missing parent */
    @Test
    fun note_with_missing_notebook_is_rejected() = runTest {
        val e = assertFailsWith<SQLiteConstraintException> {
            notes.insert(Note(title = "Orphan", notebookId = 999))
        }
        println("Q18 missing parent -> ${e::class.java.name}: ${e.message}")
    }

    /** Q18: RESTRICT */
    @Test
    fun restrict_blocks_deleting_a_notebook_with_checklists() = runTest {
        val home = notebooks.insert(Notebook(name = "Home"))
        notebooks.insertChecklist(Checklist(notebookId = home, title = "Groceries"))

        val e = assertFailsWith<SQLiteConstraintException> {
            notebooks.delete(Notebook(id = home, name = "Home"))
        }
        println("Q18 RESTRICT -> ${e::class.java.name}: ${e.message}")
    }

    /** Q19: REPLACE = DELETE + INSERT, so CASCADE wipes the children; @Upsert = UPDATE. */
    @Test
    fun replace_loses_children_but_upsert_keeps_them() = runTest {
        val id = notebooks.insert(Notebook(name = "Ideas"))
        repeat(3) { notes.insert(Note(title = "Idea $it", notebookId = id)) }

        notebooks.insertReplace(Notebook(id = id, name = "Ideas (renamed)"))
        val afterReplace = notes.count()

        repeat(3) { notes.insert(Note(title = "Idea $it", notebookId = id)) }
        notebooks.upsert(Notebook(id = id, name = "Ideas (renamed again)"))
        val afterUpsert = notes.count()

        println("Q19 notes after REPLACE -> $afterReplace, after @Upsert -> $afterUpsert")
        assertEquals(0, afterReplace)
        assertEquals(3, afterUpsert)
    }

    /** Q20: many-to-many in both directions */
    @Test
    fun note_tag_many_to_many() = runTest {
        val tags = db.tagDao()
        val shopping = notes.insert(Note(title = "Shopping"))
        val trip = notes.insert(Note(title = "Trip"))
        val personal = tags.insert(Tag(name = "personal"))
        val todo = tags.insert(Tag(name = "todo"))
        val travel = tags.insert(Tag(name = "travel"))
        tags.insertCrossRef(NoteTagCrossRef(shopping, personal))
        tags.insertCrossRef(NoteTagCrossRef(shopping, todo))
        tags.insertCrossRef(NoteTagCrossRef(trip, todo))
        tags.insertCrossRef(NoteTagCrossRef(trip, travel))

        assertEquals(setOf("personal", "todo"), tags.noteWithTags(shopping).tags.map { it.name }.toSet())
        assertEquals(setOf("Shopping", "Trip"), tags.tagWithNotes(todo).notes.map { it.title }.toSet())
        assertEquals(setOf("Trip"), tags.tagWithNotes(travel).notes.map { it.title }.toSet())
    }

    /** Q10: two embedded addresses, the second with the work_ prefix */
    @Test
    fun embedded_addresses_use_prefixed_columns() = runTest {
        db.contactDao().insert(Contact(name = "Aziz", address = Address("Navoi 1", "Tashkent"), workAddress = Address("Amir Temur 108", "Tashkent")))
        val columns = db.openHelper.readableDatabase.query("PRAGMA table_info(contact)").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
        }
        println("Q10 contact columns -> $columns")
        assertEquals(listOf("id", "name", "street", "city", "work_street", "work_city"), columns)
        assertEquals("Amir Temur 108", db.contactDao().getAll().single().workAddress.street)
    }
}
