package uz.ttpu.roomnotes

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.roomnotes.data.local.ALL_MIGRATIONS
import uz.ttpu.roomnotes.data.local.AppDatabase
import uz.ttpu.roomnotes.data.local.MIGRATION_1_2
import uz.ttpu.roomnotes.data.local.MIGRATION_3_4
import uz.ttpu.roomnotes.data.local.Priority

/** Q24 + Q25: every migration is checked against the exported schema JSON. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    private fun createVersion1WithTwoNotes() {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO notebook (id, name) VALUES (1, 'Inbox')")
            execSQL("INSERT INTO note (id, title, body, created_at, pinned, notebookId, labels, color) VALUES (1, 'First', 'one', 1000, 0, 1, '[]', 0)")
            execSQL("INSERT INTO note (id, title, body, created_at, pinned, notebookId, labels, color) VALUES (2, 'Second', 'two', 2000, 1, 1, '[\"x\"]', 5)")
            execSQL("INSERT INTO tag (id, name) VALUES (1, 'todo')")
            execSQL("INSERT INTO note_tag_cross_ref (noteId, tagId) VALUES (2, 1)")
            close()
        }
    }

    /** Q24: both rows survive and get the default priority. */
    @Test
    fun migrate_1_to_2_keeps_rows_and_adds_default_priority() {
        createVersion1WithTwoNotes()

        val db = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        db.query("SELECT id, title, priority FROM note ORDER BY id").use { c ->
            assertEquals(2, c.count)
            while (c.moveToNext()) assertEquals("NORMAL", c.getString(2))
        }
    }

    /** Q25: AutoMigration 2 -> 3 renames body to content (Room supplies the auto migration itself). */
    @Test
    fun auto_migrate_2_to_3_renames_body_to_content() {
        createVersion1WithTwoNotes()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()

        val db = helper.runMigrationsAndValidate(dbName, 3, true)

        db.query("SELECT content FROM note ORDER BY id").use { c ->
            c.moveToFirst(); assertEquals("one", c.getString(0))
            c.moveToNext(); assertEquals("two", c.getString(0))
        }
    }

    /** Q25: manual table rebuild 3 -> 4 drops `color` and keeps the data and the tag links. */
    @Test
    fun migrate_3_to_4_drops_color_and_keeps_data() {
        createVersion1WithTwoNotes()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        helper.runMigrationsAndValidate(dbName, 3, true).close()

        val db = helper.runMigrationsAndValidate(dbName, 4, true, MIGRATION_3_4)

        val columns = db.query("PRAGMA table_info(note)").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
        }
        println("Q25 note columns after v4 -> $columns")
        assertEquals(false, "color" in columns)
        db.query("SELECT COUNT(*) FROM note").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM note_tag_cross_ref").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    /** All the way from 1 to the current version through the real Room builder. */
    @Test
    fun migrate_all_the_way_with_room() {
        createVersion1WithTwoNotes()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
        val notes = runBlocking { room.noteDao().getAll() }
        println("Q25 after 1 -> 4: ${notes.map { "${it.title}/${it.content}/${it.priority}" }}")
        assertEquals(listOf("Second", "First"), notes.map { it.title })
        assertEquals(listOf("two", "one"), notes.map { it.content })
        assertEquals(Priority.NORMAL, notes.first().priority)
        room.close()
    }

    /** Q25: a phone with version-2 data gets an app at version 4 that ships no migration. */
    @Test
    fun shipping_without_a_migration_crashes_on_open() {
        createVersion1WithTwoNotes()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .build()
        val error = assertFailsWith<IllegalStateException> { runBlocking { room.noteDao().getAll() } }
        println("Q25 no migration -> ${error::class.java.name}: ${error.message}")
        room.close()
    }

    /** Q25: the same, but with the destructive fallback (acceptable in a debug build only). */
    @Test
    fun destructive_fallback_opens_but_loses_the_data() {
        createVersion1WithTwoNotes()
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
        val notes = runBlocking { room.noteDao().getAll() }
        println("Q25 destructive fallback -> notes after open: ${notes.size}")
        assertEquals(0, notes.size)
        room.close()
    }
}
