package uz.ttpu.roomnotes.ui.users

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import uz.ttpu.roomnotes.data.local.DatabaseProvider
import uz.ttpu.roomnotes.data.remote.ApiInstance
import uz.ttpu.roomnotes.data.repository.User
import uz.ttpu.roomnotes.data.repository.UserRepository

class UsersViewModel(private val repository: UserRepository) : ViewModel() {

    val users: StateFlow<List<User>> = repository.users
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _status.value = "Refreshing…"
            _status.value = repository.refresh().fold(
                onSuccess = { null },
                onFailure = { "Offline — showing cached users (${it::class.java.simpleName})" },
            )
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val db = DatabaseProvider.get(checkNotNull(this[APPLICATION_KEY]))
                UsersViewModel(UserRepository(db.userDao(), ApiInstance.service))
            }
        }
    }
}

@Composable
fun UsersScreen(viewModel: UsersViewModel = viewModel(factory = UsersViewModel.Factory)) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("GitHub users (Room cache)", style = MaterialTheme.typography.titleLarge)
        status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = viewModel::refresh) { Text("Refresh") }
        LazyColumn {
            items(users, key = { it.id }) { user ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(user.login, style = MaterialTheme.typography.titleMedium)
                    Text("id ${user.id}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
