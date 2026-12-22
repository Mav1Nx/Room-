package uz.ttpu.roomnotes.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RenameColumn
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec

@Database(
    entities = [
        Notebook::class,
        Note::class,
        Checklist::class,
        Tag::class,
        NoteTagCrossRef::class,
        Contact::class,
        UserEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        // Q25: a rename is ambiguous for Room (rename? or drop + add?), so the spec tells it.
        AutoMigration(from = 2, to = 3, spec = AppDatabase.RenameBodyToContent::class),
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun notebookDao(): NotebookDao
    abstract fun tagDao(): TagDao
    abstract fun contactDao(): ContactDao
    abstract fun userDao(): UserDao

    @RenameColumn(tableName = "note", fromColumnName = "body", toColumnName = "content")
    class RenameBodyToContent : AutoMigrationSpec
}
