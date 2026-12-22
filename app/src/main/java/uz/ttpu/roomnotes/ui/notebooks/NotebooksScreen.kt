package uz.ttpu.roomnotes.ui.notebooks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ttpu.roomnotes.data.local.DEFAULT_NOTEBOOK_ID
import uz.ttpu.roomnotes.data.local.DatabaseProvider
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.data.local.NoteDao
import uz.ttpu.roomnotes.data.local.Notebook
import uz.ttpu.roomnotes.data.local.NotebookDao
import uz.ttpu.roomnotes.data.local.NotebookWithNotes

/** Q16: notebooks with their notes; deleting a notebook cascades to its notes. */
class NotebooksViewModel(
    private val notebookDao: NotebookDao,
    private val noteDao: NoteDao,
) : ViewModel() {

    val notebooks: StateFlow<List<NotebookWithNotes>> = notebookDao.observeNotebooksWithNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addNotebook(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { notebookDao.insert(Notebook(name = name.trim())) }
    }

    fun addNote(notebookId: Long) {
        viewModelScope.launch {
            val count = noteDao.count() + 1
            noteDao.insert(Note(title = "Note $count", notebookId = notebookId))
        }
    }

    fun delete(notebook: Notebook) {
        if (notebook.id == DEFAULT_NOTEBOOK_ID) return // keep the Inbox
        viewModelScope.launch { notebookDao.delete(notebook) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val db = DatabaseProvider.get(checkNotNull(this[APPLICATION_KEY]))
                NotebooksViewModel(db.notebookDao(), db.noteDao())
            }
        }
    }
}

@Composable
fun NotebooksScreen(viewModel: NotebooksViewModel = viewModel(factory = NotebooksViewModel.Factory)) {
    val notebooks by viewModel.notebooks.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("New notebook") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { viewModel.addNotebook(name); name = "" }) { Text("Add") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notebooks, key = { it.notebook.id }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "${item.notebook.name} (${item.notes.size})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        item.notes.forEach { Text("• ${it.title}") }
                        Row {
                            TextButton(onClick = { viewModel.addNote(item.notebook.id) }) { Text("Add note") }
                            if (item.notebook.id != DEFAULT_NOTEBOOK_ID) {
                                TextButton(onClick = { viewModel.delete(item.notebook) }) {
                                    Text("Delete (cascades)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
