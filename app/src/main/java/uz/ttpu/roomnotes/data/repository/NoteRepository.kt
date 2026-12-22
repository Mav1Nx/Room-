package uz.ttpu.roomnotes.data.repository

import kotlinx.coroutines.flow.Flow
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.local.NoteDao

/** Q12/Q28: the ViewModel depends on this interface, so tests can pass an in-memory fake. */
interface NoteRepository {
    fun observeNotes(): Flow<List<Note>>
    fun searchNotes(query: String): Flow<List<Note>>
    suspend fun addNote(note: Note): Long
    suspend fun deleteNote(id: Long)
    suspend fun setPinned(id: Long, pinned: Boolean)
}

class RoomNoteRepository(private val dao: NoteDao) : NoteRepository {
    override fun observeNotes(): Flow<List<Note>> = dao.observeAll()
    override fun searchNotes(query: String): Flow<List<Note>> = dao.search(query)
    override suspend fun addNote(note: Note): Long = dao.insert(note)
    override suspend fun deleteNote(id: Long) {
        dao.deleteById(id)
    }
    override suspend fun setPinned(id: Long, pinned: Boolean) {
        val note = dao.getById(id) ?: return
        dao.update(note.copy(pinned = pinned))
    }
}
