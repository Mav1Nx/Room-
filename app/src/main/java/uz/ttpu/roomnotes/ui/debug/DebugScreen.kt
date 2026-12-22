package uz.ttpu.roomnotes.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ttpu.roomnotes.data.local.AppDatabase
import uz.ttpu.roomnotes.data.local.DatabaseProvider
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.local.NoteTagCrossRef
import uz.ttpu.roomnotes.data.local.NoteWithTags
import uz.ttpu.roomnotes.data.local.Tag
import uz.ttpu.roomnotes.data.local.TagWithNotes

class DebugViewModel(private val db: AppDatabase) : ViewModel() {

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    val notesWithTags: StateFlow<List<NoteWithTags>> = db.tagDao().observeNotesWithTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tagsWithNotes: StateFlow<List<TagWithNotes>> = db.tagDao().observeTagsWithNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Q8: the blocking DAO function called straight from onClick (the main thread). */
    fun callBlockingOnMainThread() {
        _message.value = try {
            "Loaded ${db.noteDao().getAllBlocking().size} notes"
        } catch (e: IllegalStateException) {
            "${e::class.java.name}: ${e.message}"
        }
    }

    /** Q8: the suspend version from viewModelScope (Dispatchers.Main) works: Room switches threads itself. */
    fun callSuspendFromViewModelScope() {
        viewModelScope.launch {
            val notes = db.noteDao().getAll()
            _message.value = "getAll() returned ${notes.size} notes; coroutine resumed on " +
                Thread.currentThread().name
        }
    }

    /** Q20: two notes, three tags, several combinations. */
    fun seedTags() {
        viewModelScope.launch {
            val notes = db.noteDao()
            val tags = db.tagDao()
            val shopping = notes.insert(Note(title = "Shopping list"))
            val trip = notes.insert(Note(title = "Trip to Samarkand"))
            val personal = tags.insert(Tag(name = "personal-${System.nanoTime() % 1000}"))
            val todo = tags.insert(Tag(name = "todo-${System.nanoTime() % 1000}"))
            val travel = tags.insert(Tag(name = "travel-${System.nanoTime() % 1000}"))
            tags.insertCrossRef(NoteTagCrossRef(shopping, personal))
            tags.insertCrossRef(NoteTagCrossRef(shopping, todo))
            tags.insertCrossRef(NoteTagCrossRef(trip, todo))
            tags.insertCrossRef(NoteTagCrossRef(trip, travel))
            _message.value = "Seeded 2 notes and 3 tags"
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { DebugViewModel(DatabaseProvider.get(checkNotNull(this[APPLICATION_KEY]))) }
        }
    }
}

@Composable
fun DebugScreen(viewModel: DebugViewModel = viewModel(factory = DebugViewModel.Factory)) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    val notesWithTags by viewModel.notesWithTags.collectAsStateWithLifecycle()
    val tagsWithNotes by viewModel.tagsWithNotes.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Main-thread rule (Q8)", style = MaterialTheme.typography.titleMedium)
        Button(onClick = viewModel::callBlockingOnMainThread) { Text("getAllBlocking() on main thread") }
        Button(onClick = viewModel::callSuspendFromViewModelScope) { Text("suspend getAll() from viewModelScope") }
        Text(message)

        HorizontalDivider()
        Text("Many-to-many (Q20)", style = MaterialTheme.typography.titleMedium)
        Button(onClick = viewModel::seedTags) { Text("Seed notes and tags") }
        Text("Tags of each note:", style = MaterialTheme.typography.labelLarge)
        notesWithTags.filter { it.tags.isNotEmpty() }.forEach { item ->
            Text("${item.note.title}: ${item.tags.joinToString { it.name }}")
        }
        Text("Notes of each tag:", style = MaterialTheme.typography.labelLarge)
        tagsWithNotes.forEach { item ->
            Text("${item.tag.name}: ${item.notes.joinToString { it.title }}")
        }
    }
}
