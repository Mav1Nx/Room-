package uz.ttpu.roomnotes.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NotebookDao {
    @Insert
    suspend fun insert(notebook: Notebook): Long

    /** Q19: REPLACE deletes the conflicting row first (and CASCADE deletes its notes!). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(notebook: Notebook): Long

    /** Q19: a real upsert — UPDATE when the row exists, so children are untouched. */
    @Upsert
    suspend fun upsert(notebook: Notebook)

    @Delete
    suspend fun delete(notebook: Notebook): Int

    @Query("SELECT * FROM notebook ORDER BY name")
    fun observeAll(): Flow<List<Notebook>>

    /** Q16: @Transaction — the notebook rows and their notes are read in one consistent snapshot. */
    @Transaction
    @Query("SELECT * FROM notebook ORDER BY name")
    fun observeNotebooksWithNotes(): Flow<List<NotebookWithNotes>>

    @Insert
    suspend fun insertChecklist(checklist: Checklist): Long
}

@Dao
interface TagDao {
    @Insert
    suspend fun insert(tag: Tag): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(ref: NoteTagCrossRef)

    @Query("DELETE FROM note_tag_cross_ref")
    suspend fun clearCrossRefs()

    @Transaction
    @Query("SELECT * FROM note ORDER BY title")
    fun observeNotesWithTags(): Flow<List<NoteWithTags>>

    @Transaction
    @Query("SELECT * FROM tag ORDER BY name")
    fun observeTagsWithNotes(): Flow<List<TagWithNotes>>

    @Transaction
    @Query("SELECT * FROM note WHERE id = :noteId")
    suspend fun noteWithTags(noteId: Long): NoteWithTags

    @Transaction
    @Query("SELECT * FROM tag WHERE id = :tagId")
    suspend fun tagWithNotes(tagId: Long): TagWithNotes
}

@Dao
interface ContactDao {
    @Insert
    suspend fun insert(contact: Contact): Long

    @Query("SELECT * FROM contact")
    suspend fun getAll(): List<Contact>
}

@Dao
interface UserDao {
    @Query("SELECT * FROM user ORDER BY login")
    fun observeAll(): Flow<List<UserEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(users: List<UserEntity>)

    @Query("DELETE FROM user")
    suspend fun deleteAll()

    /** Q29: replace the whole cache atomically — readers never see an empty table in between. */
    @Transaction
    suspend fun replaceAll(users: List<UserEntity>) {
        deleteAll()
        insertAll(users)
    }
}
