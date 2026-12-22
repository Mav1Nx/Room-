package uz.ttpu.roomnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.ttpu.roomnotes.data.local.Converters
import uz.ttpu.roomnotes.data.local.Priority
import java.time.Instant

/** Q9: round trips through every converter. */
class ConvertersTest {

    private val converters = Converters()

    private fun roundTrip(list: List<String>) = converters.jsonToList(converters.listToJson(list))

    @Test
    fun empty_list_round_trips() {
        assertEquals(emptyList<String>(), roundTrip(emptyList()))
    }

    @Test
    fun tag_with_a_comma_round_trips() {
        val tags = listOf("milk, eggs", "bread")
        assertEquals(tags, roundTrip(tags)) // comma-joining would have produced 3 tags
    }

    @Test
    fun tag_with_a_quote_round_trips() {
        val tags = listOf("say \"salom\"", "it's")
        assertEquals(tags, roundTrip(tags))
    }

    @Test
    fun cyrillic_tags_round_trip() {
        val tags = listOf("Привет", "Salom")
        assertEquals(tags, roundTrip(tags))
    }

    @Test
    fun null_instant_round_trips() {
        assertNull(converters.instantToLong(null))
        assertNull(converters.longToInstant(null))
    }

    @Test
    fun instant_round_trips_with_millisecond_precision() {
        val instant = Instant.ofEpochMilli(1_733_300_000_123)
        assertEquals(instant, converters.longToInstant(converters.instantToLong(instant)))
    }

    @Test
    fun priority_is_stored_by_name() {
        assertEquals("HIGH", converters.priorityToString(Priority.HIGH))
        Priority.entries.forEach { assertEquals(it, converters.stringToPriority(converters.priorityToString(it))) }
    }
}
