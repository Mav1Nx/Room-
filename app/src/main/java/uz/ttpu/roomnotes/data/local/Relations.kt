package uz.ttpu.roomnotes.data.local

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

/** Q16: one notebook -> many notes. Room loads the relation with a second query. */
data class NotebookWithNotes(
    @Embedded val notebook: Notebook,
    @Relation(parentColumn = "id", entityColumn = "notebookId")
    val notes: List<Note>,
)

/** Q20: tags of a note (through the junction table). */
data class NoteWithTags(
    @Embedded val note: Note,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteTagCrossRef::class, parentColumn = "noteId", entityColumn = "tagId"),
    )
    val tags: List<Tag>,
)

/** Q20: notes of a tag (the other direction). */
data class TagWithNotes(
    @Embedded val tag: Tag,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteTagCrossRef::class, parentColumn = "tagId", entityColumn = "noteId"),
    )
    val notes: List<Note>,
)
