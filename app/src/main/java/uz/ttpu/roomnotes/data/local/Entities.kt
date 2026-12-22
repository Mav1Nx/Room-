package uz.ttpu.roomnotes.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(tableName = "notebook")
data class Notebook(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

/**
 * Q3 + Q16: a note belongs to one notebook. Deleting the notebook deletes its notes (CASCADE).
 * `created_at` and `notebookId` are indexed: we filter/sort by the first and join on the second.
 */
@Entity(
    tableName = "note",
    foreignKeys = [
        ForeignKey(
            entity = Notebook::class,
            parentColumns = ["id"],
            childColumns = ["notebookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("created_at"), Index("notebookId")],
)
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Instant = Instant.now(),
    val pinned: Boolean = false,
    val notebookId: Long = DEFAULT_NOTEBOOK_ID,
    /** Q9: stored as a JSON string through [Converters]. */
    val labels: List<String> = emptyList(),
    /** Added in schema version 2 (Q24). Stored by name through [Converters]. */
    @ColumnInfo(defaultValue = "NORMAL") val priority: Priority = Priority.NORMAL,
) {
    /** UI-only flag: Room does not store it (no column). */
    @Ignore
    var isSelected: Boolean = false
}

enum class Priority { LOW, NORMAL, HIGH }

const val DEFAULT_NOTEBOOK_ID = 1L

/** Q18: a child with RESTRICT — a notebook that still has checklists cannot be deleted. */
@Entity(
    tableName = "checklist",
    foreignKeys = [
        ForeignKey(
            entity = Notebook::class,
            parentColumns = ["id"],
            childColumns = ["notebookId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("notebookId")],
)
data class Checklist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val notebookId: Long,
    val title: String,
)

/** Q20: many-to-many notes <-> tags. */
@Entity(tableName = "tag", indices = [Index(value = ["name"], unique = true)])
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "note_tag_cross_ref",
    primaryKeys = ["noteId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("noteId"), Index("tagId")],
)
data class NoteTagCrossRef(
    val noteId: Long,
    val tagId: Long,
)

/** Q10: two embedded addresses; the second one needs a prefix or the column names clash. */
data class Address(
    val street: String,
    val city: String,
)

@Entity(tableName = "contact")
data class Contact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @Embedded val address: Address,
    @Embedded(prefix = "work_") val workAddress: Address,
)

/** Q29: offline cache of GitHub users. */
@Entity(tableName = "user")
data class UserEntity(
    @PrimaryKey val id: Long,
    val login: String,
    val avatarUrl: String?,
)
