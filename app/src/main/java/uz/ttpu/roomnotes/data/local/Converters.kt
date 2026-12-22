package uz.ttpu.roomnotes.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json
import java.time.Instant

/** Q9: Room stores primitives, String and ByteArray; everything else goes through a converter. */
class Converters {

    @TypeConverter
    fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    /** A real JSON array: commas and quotes inside a tag survive, unlike "a,b".split(','). */
    @TypeConverter
    fun listToJson(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToList(value: String): List<String> = Json.decodeFromString(value)

    /** Stored by NAME, not ordinal: reordering or inserting enum constants cannot corrupt old rows. */
    @TypeConverter
    fun priorityToString(value: Priority): String = value.name

    @TypeConverter
    fun stringToPriority(value: String): Priority = Priority.valueOf(value)
}
