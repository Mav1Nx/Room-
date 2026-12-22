package uz.ttpu.roomnotes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import uz.ttpu.roomnotes.ui.debug.DebugScreen
import uz.ttpu.roomnotes.ui.notebooks.NotebooksScreen
import uz.ttpu.roomnotes.ui.notes.NoteRoute
import uz.ttpu.roomnotes.ui.theme.RoomNotesTheme
import uz.ttpu.roomnotes.ui.users.UsersScreen

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Notes", Icons.Default.Edit),
    Tab("Notebooks", Icons.AutoMirrored.Filled.List),
    Tab("Users", Icons.Default.Person),
    Tab("Debug", Icons.Default.Build),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoomNotesTheme {
                var selected by rememberSaveable { mutableIntStateOf(0) }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { index, tab ->
                                NavigationBarItem(
                                    selected = selected == index,
                                    onClick = { selected = index },
                                    icon = { Icon(tab.icon, contentDescription = null) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        when (selected) {
                            0 -> NoteRoute()
                            1 -> NotebooksScreen()
                            2 -> UsersScreen()
                            else -> DebugScreen()
                        }
                    }
                }
            }
        }
    }
}
