package uz.ttpu.roomnotes

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import uz.ttpu.roomnotes.data.local.AppDatabase
import uz.ttpu.roomnotes.data.local.DEFAULT_NOTEBOOK_ID
import uz.ttpu.roomnotes.data.local.Notebook

/** Q26: every test gets its own fresh in-memory database, closed afterwards. */
abstract class DbTestBase {
    protected lateinit var db: AppDatabase

    @Before
    fun createDb() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries() // fine in tests only
            .build()
        kotlinx.coroutines.runBlocking { db.notebookDao().insert(Notebook(id = DEFAULT_NOTEBOOK_ID, name = "Inbox")) }
    }

    @After
    fun closeDb() {
        db.close()
    }
}
