package uz.ttpu.roomnotes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ttpu.roomnotes.data.local.DatabaseProvider
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.repository.NoteRepository
import uz.ttpu.roomnotes.data.repository.RoomNoteRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Q15: what the composable sees — never the Room entity. */
data class NoteUi(
    val id: Long,
    val title: String,
    val preview: String,
    val dateText: String,
    val pinned: Boolean,
)

/** Q15: ordering is a UI concern, applied in the ViewModel, not four DAO functions. */
sealed interface SortOrder {
    val comparator: Comparator<Note>

    data object ByDate : SortOrder {
        override val comparator: Comparator<Note> =
            compareByDescending<Note> { it.createdAt }.thenBy { it.id }
    }

    /** Same titles are ordered newest first, so the result is deterministic. */
    data object ByTitle : SortOrder {
        override val comparator: Comparator<Note> =
            compareBy<Note, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenByDescending { it.createdAt }
                .thenBy { it.id }
    }

    data object PinnedFirst : SortOrder {
        override val comparator: Comparator<Note> =
            compareByDescending<Note> { it.pinned }.thenByDescending { it.createdAt }.thenBy { it.id }
    }
}

const val MAX_TITLE_LENGTH = 100
const val SEARCH_DEBOUNCE_MS = 300L

class NoteViewModel(
    private val repository: NoteRepository,
    private val clock: () -> Instant = Instant::now,
) : ViewModel() {

    private val query = MutableStateFlow("")
    val searchQuery: StateFlow<String> = query.asStateFlow()

    private val sortOrder = MutableStateFlow<SortOrder>(SortOrder.ByDate)
    val currentSortOrder: StateFlow<SortOrder> = sortOrder.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Q13/Q14: query -> debounce(300) -> flatMapLatest(search) -> combine(sort) -> stateIn.
     * WhileSubscribed(5_000) keeps the Room query alive through a rotation (the UI is back in
     * well under 5 s) but stops it when the app stays in the background.
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val notes: StateFlow<List<NoteUi>> = combine(
        query
            .debounce(SEARCH_DEBOUNCE_MS)
            .distinctUntilChanged()
            .flatMapLatest { q ->
                if (q.isBlank()) repository.observeNotes() else repository.searchNotes(q.trim())
            },
        sortOrder,
    ) { notes, order ->
        notes.sortedWith(order.comparator).map { it.toUi() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onSortOrderChange(order: SortOrder) {
        sortOrder.value = order
    }

    /** Q12: validation lives here, not in the composable. Returns true when the note is accepted. */
    fun addNote(title: String, content: String = ""): Boolean {
        val trimmed = title.trim()
        val problem = when {
            trimmed.isEmpty() -> "Title cannot be blank"
            trimmed.length > MAX_TITLE_LENGTH -> "Title is longer than $MAX_TITLE_LENGTH characters"
            else -> null
        }
        _error.value = problem
        if (problem != null) return false

        // Take the timestamp now (the moment of the tap), not when the coroutine gets to run.
        val note = Note(title = trimmed, content = content.trim(), createdAt = clock())
        viewModelScope.launch { repository.addNote(note) }
        return true
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    fun setPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(id, pinned) }
    }

    companion object {
        /** Q11: the default factory cannot pass a DAO, so we describe how to build the ViewModel. */
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                NoteViewModel(RoomNoteRepository(DatabaseProvider.get(app).noteDao()))
            }
        }

        private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")
    }

    private fun Note.toUi() = NoteUi(
        id = id,
        title = title,
        preview = content.take(60),
        dateText = dateFormatter.format(createdAt.atZone(ZoneId.systemDefault())),
        pinned = pinned,
    )
}
