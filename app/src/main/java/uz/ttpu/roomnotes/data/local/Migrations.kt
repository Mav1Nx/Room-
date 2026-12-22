package uz.ttpu.roomnotes.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Q24: version 1 -> 2 adds `priority` with a default, so existing rows get 'NORMAL'. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `note` ADD COLUMN `priority` TEXT NOT NULL DEFAULT 'NORMAL'")
    }
}

/**
 * Q25: version 3 -> 4 removes the `color` column with the classic table rebuild:
 * create the new table, copy the data, drop the old table, rename, recreate the indices.
 * (Room runs migrations before it turns foreign keys on, so dropping `note` does not cascade.)
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `note_new` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`content` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, " +
                "`pinned` INTEGER NOT NULL, " +
                "`notebookId` INTEGER NOT NULL, " +
                "`labels` TEXT NOT NULL, " +
                "`priority` TEXT NOT NULL DEFAULT 'NORMAL', " +
                "FOREIGN KEY(`notebookId`) REFERENCES `notebook`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `note_new` (`id`, `title`, `content`, `created_at`, `pinned`, `notebookId`, `labels`, `priority`) " +
                "SELECT `id`, `title`, `content`, `created_at`, `pinned`, `notebookId`, `labels`, `priority` FROM `note`",
        )
        db.execSQL("DROP TABLE `note`")
        db.execSQL("ALTER TABLE `note_new` RENAME TO `note`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_created_at` ON `note` (`created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_notebookId` ON `note` (`notebookId`)")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_3_4)
