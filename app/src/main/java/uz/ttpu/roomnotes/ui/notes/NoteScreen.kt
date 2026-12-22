package uz.ttpu.roomnotes.ui.notes

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun NoteRoute(viewModel: NoteViewModel = viewModel(factory = NoteViewModel.Factory)) {
    // Q11: with the factory the same instance survives rotation (same hashCode in Logcat).
    // Built by hand — `remember { NoteViewModel(RoomNoteRepository(dao)) }` — it is a new object
    // after every rotation, and its state is lost.
    LaunchedEffect(viewModel) { Log.d("VmIdentity", "NoteViewModel@${viewModel.hashCode()}") }

    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.currentSortOrder.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    NoteScreen(
        notes = notes,
        query = query,
        sortOrder = sortOrder,
        error = error,
        onQueryChange = viewModel::onQueryChange,
        onSortOrderChange = viewModel::onSortOrderChange,
        onAdd = viewModel::addNote,
        onDelete = viewModel::deleteNote,
        onPinnedChange = viewModel::setPinned,
    )
}

/** Q12: the screen only reads state and calls lambdas — no database in sight. */
@Composable
fun NoteScreen(
    notes: List<NoteUi>,
    query: String,
    sortOrder: SortOrder,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onAdd: (title: String, content: String) -> Boolean,
    onDelete: (Long) -> Unit,
    onPinnedChange: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            isError = error != null,
            supportingText = { error?.let { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Content") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = {
            if (onAdd(title, content)) {
                title = ""
                content = ""
            }
        }) { Text("Add") }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search titles") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(SortOrder.ByDate to "Date", SortOrder.ByTitle to "Title", SortOrder.PinnedFirst to "Pinned")
                .forEach { (order, label) ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { onSortOrderChange(order) },
                        label = { Text(label) },
                    )
                }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes, key = { it.id }) { note ->
                NoteCard(note, onDelete = { onDelete(note.id) }, onPinnedChange = { onPinnedChange(note.id, it) })
            }
        }
    }
}

@Composable
private fun NoteCard(note: NoteUi, onDelete: () -> Unit, onPinnedChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(note.title, style = MaterialTheme.typography.titleMedium)
                if (note.preview.isNotBlank()) Text(note.preview, style = MaterialTheme.typography.bodyMedium)
                Text(note.dateText, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { onPinnedChange(!note.pinned) }) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = if (note.pinned) "Unpin" else "Pin",
                    tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
    }
}
