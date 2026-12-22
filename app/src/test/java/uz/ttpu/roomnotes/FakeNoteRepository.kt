package uz.ttpu.roomnotes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.repository.NoteRepository

/** Q12/Q28: an in-memory stand-in for Room, backed by a MutableStateFlow. */
class FakeNoteRepository(initial: List<Note> = emptyList()) : NoteRepository {
    val notes = MutableStateFlow(initial)
    var searchCalls = 0
        private set
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0) + 1

    override fun observeNotes(): Flow<List<Note>> = notes

    override fun searchNotes(query: String): Flow<List<Note>> {
        searchCalls++
        return notes.map { list -> list.filter { it.title.contains(query, ignoreCase = true) } }
    }

    override suspend fun addNote(note: Note): Long {
        val id = nextId++
        notes.update { it + note.copy(id = id) }
        return id
    }

    override suspend fun deleteNote(id: Long) {
        notes.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun setPinned(id: Long, pinned: Boolean) {
        notes.update { list -> list.map { if (it.id == id) it.copy(pinned = pinned) else it } }
    }
}
