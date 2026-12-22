package uz.ttpu.roomnotes.data.local

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface NoteDao {

    // Q4: write operations and what they return
    @Insert
    suspend fun insert(note: Note): Long                 // new row id

    @Insert
    suspend fun insertAll(notes: List<Note>): List<Long> // new row ids

    @Update
    suspend fun update(note: Note): Int                  // rows changed (0 if the id does not exist)

    @Delete
    suspend fun delete(note: Note): Int                  // rows deleted

    @Query("DELETE FROM note WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Upsert
    suspend fun upsert(note: Note): Long                 // row id when inserted, -1 when updated

    // Q6: queries
    @Query("SELECT * FROM note ORDER BY created_at DESC")
    fun observeAll(): Flow<List<Note>>

    @Query("SELECT * FROM note WHERE id = :id")
    suspend fun getById(id: Long): Note?

    @Query("SELECT * FROM note WHERE title LIKE '%' || :q || '%' ORDER BY created_at DESC")
    fun search(q: String): Flow<List<Note>>

    @Query("SELECT * FROM note WHERE title LIKE '%' || :q || '%' ORDER BY created_at DESC")
    suspend fun searchOnce(q: String): List<Note>

    @Query("SELECT COUNT(*) FROM note")
    suspend fun count(): Int

    @Query("SELECT * FROM note WHERE created_at > :after ORDER BY created_at DESC")
    suspend fun createdAfter(after: Instant): List<Note>

    // Q7/Q8: the same query with four return types
    @Query("SELECT * FROM note ORDER BY created_at DESC")
    suspend fun getAll(): List<Note>                     // suspend: Room moves it off the main thread

    @Query("SELECT * FROM note ORDER BY created_at DESC")
    fun getAllBlocking(): List<Note>                     // blocking: throws on the main thread

    @Query("SELECT COUNT(*) FROM note")
    fun countLive(): LiveData<Int>                       // observable: Room queries on a background executor
}
