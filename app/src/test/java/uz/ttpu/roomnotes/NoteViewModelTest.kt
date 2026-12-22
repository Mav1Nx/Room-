package uz.ttpu.roomnotes

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import uz.ttpu.roomnotes.data.local.Note
import uz.ttpu.roomnotes.ui.notes.MAX_TITLE_LENGTH
import uz.ttpu.roomnotes.ui.notes.NoteViewModel
import uz.ttpu.roomnotes.ui.notes.SortOrder
import java.time.Instant

/** Q12, Q15, Q28: JVM tests — no Room, no Android device. */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val t0: Instant = Instant.parse("2026-12-01T10:00:00Z")
    private fun at(minutes: Long): Instant = t0.plusSeconds(minutes * 60)

    /** stateIn(WhileSubscribed) only runs while somebody collects — like the UI would. */
    private fun TestScope.subscribe(vm: NoteViewModel) {
        backgroundScope.launch { vm.notes.collect() }
    }

    // ---- Q12 validation ----

    @Test
    fun blank_title_is_rejected() = runTest {
        val repo = FakeNoteRepository()
        val vm = NoteViewModel(repo) { t0 }

        assertFalse(vm.addNote("   "))
        advanceUntilIdle()

        assertEquals("Title cannot be blank", vm.error.value)
        assertTrue(repo.notes.value.isEmpty())
    }

    @Test
    fun title_is_trimmed() = runTest {
        val repo = FakeNoteRepository()
        val vm = NoteViewModel(repo) { t0 }

        assertTrue(vm.addNote("  Buy bread  "))
        advanceUntilIdle()

        assertEquals("Buy bread", repo.notes.value.single().title)
        assertNull(vm.error.value)
    }

    @Test
    fun title_longer_than_100_is_rejected_and_exactly_100_is_accepted() = runTest {
        val repo = FakeNoteRepository()
        val vm = NoteViewModel(repo) { t0 }

        assertFalse(vm.addNote("x".repeat(MAX_TITLE_LENGTH + 1)))
        assertNotNull(vm.error.value)
        assertTrue(vm.addNote("x".repeat(MAX_TITLE_LENGTH)))
        advanceUntilIdle()

        assertEquals(1, repo.notes.value.size)
    }

    // ---- Q28 loading / adding / deleting ----

    @Test
    fun loading_shows_existing_notes_newest_first() = runTest {
        val repo = FakeNoteRepository(
            listOf(Note(id = 1, title = "old", createdAt = at(0)), Note(id = 2, title = "new", createdAt = at(5))),
        )
        val vm = NoteViewModel(repo) { t0 }
        subscribe(vm)

        assertTrue(vm.notes.value.isEmpty()) // initial value of stateIn
        advanceUntilIdle()

        assertEquals(listOf("new", "old"), vm.notes.value.map { it.title })
    }

    @Test
    fun adding_and_deleting_update_the_list() = runTest {
        val repo = FakeNoteRepository()
        var now = t0
        val vm = NoteViewModel(repo) { now }
        subscribe(vm)

        vm.addNote("first"); now = at(1)
        vm.addNote("second")
        advanceUntilIdle()
        assertEquals(listOf("second", "first"), vm.notes.value.map { it.title })

        vm.deleteNote(vm.notes.value.first().id)
        advanceUntilIdle()
        assertEquals(listOf("first"), vm.notes.value.map { it.title })
    }

    // ---- Q14 debounce ----

    @Test
    fun typing_quickly_runs_one_search() = runTest {
        val repo = FakeNoteRepository(listOf(Note(id = 1, title = "Salom", createdAt = t0)))
        val vm = NoteViewModel(repo) { t0 }
        subscribe(vm)
        advanceUntilIdle()

        "Salom".forEachIndexed { i, _ ->
            vm.onQueryChange("Salom".take(i + 1))
            advanceTimeBy(50) // 50 ms between key presses
        }
        advanceUntilIdle()

        assertEquals(1, repo.searchCalls)
        assertEquals(listOf("Salom"), vm.notes.value.map { it.title })
    }

    // ---- Q15 sort orders (five notes, two with the same title) ----

    private fun fiveNotes() = listOf(
        Note(id = 1, title = "Banana", createdAt = at(1)),
        Note(id = 2, title = "apple", createdAt = at(2), pinned = true),
        Note(id = 3, title = "Cherry", createdAt = at(3)),
        Note(id = 4, title = "Banana", createdAt = at(4)),
        Note(id = 5, title = "Date", createdAt = at(5), pinned = true),
    )

    @Test
    fun the_three_sort_orders() = runTest {
        val vm = NoteViewModel(FakeNoteRepository(fiveNotes())) { t0 }
        subscribe(vm)
        advanceUntilIdle()

        // newest first
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), vm.notes.value.map { it.id })

        // by title, case-insensitive; the two "Banana" notes: newer one first
        vm.onSortOrderChange(SortOrder.ByTitle)
        runCurrent()
        assertEquals(listOf(2L, 4L, 1L, 3L, 5L), vm.notes.value.map { it.id })

        // pinned first, then newest first
        vm.onSortOrderChange(SortOrder.PinnedFirst)
        runCurrent()
        assertEquals(listOf(5L, 2L, 4L, 3L, 1L), vm.notes.value.map { it.id })
    }
}
