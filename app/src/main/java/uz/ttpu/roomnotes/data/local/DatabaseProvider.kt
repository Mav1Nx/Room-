package uz.ttpu.roomnotes.data.local

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import uz.ttpu.roomnotes.BuildConfig
import java.util.concurrent.Executors

/** One database instance per process (opening Room is expensive). */
object DatabaseProvider {

    @Volatile
    private var instance: AppDatabase? = null

    fun get(context: Context): AppDatabase =
        instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

    private fun build(context: Context): AppDatabase {
        val builder = Room.databaseBuilder(context, AppDatabase::class.java, "notes.db")
            .addMigrations(*ALL_MIGRATIONS)
            .addCallback(SeedDefaultNotebook)

        if (BuildConfig.DEBUG) {
            // Q14: log every SQL statement Room executes, with its bind arguments.
            builder.setQueryCallback(
                { sql, args -> Log.d("RoomSQL", "$sql | args=$args") },
                Executors.newSingleThreadExecutor(),
            )
            // Q25: wiping data instead of crashing is acceptable in a debug build only.
            // builder.fallbackToDestructiveMigration(dropAllTables = true)
        }
        // Q8: builder.allowMainThreadQueries() exists for tests/prototypes — never in production.
        return builder.build()
    }

    /** Every note needs a notebook: create "Inbox" (id 1) when the database file is created. */
    private object SeedDefaultNotebook : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT INTO notebook (id, name) VALUES ($DEFAULT_NOTEBOOK_ID, 'Inbox')")
        }
    }
}
