# RoomNotes — Room practice (Lecture 21)

A notes app with notebooks, tags, search, sorting, migrations and an offline-first GitHub users cache.
Package `uz.ttpu.roomnotes`, Kotlin, Jetpack Compose, Room 2.8 with KSP, min SDK 26, target SDK 37.

- **Answers and observations for all 30 questions:** [NOTES.md](NOTES.md)
- **Tabs:** Notes (add, search with debounce, sort, pin, delete) · Notebooks (notebooks with their notes) ·
  Users (GitHub users cached in Room) · Debug (main-thread rule, many-to-many demo)

## ER diagram (schema version 4)

```mermaid
erDiagram
    notebook ||--o{ note : "notebookId — ON DELETE CASCADE"
    notebook ||--o{ checklist : "notebookId — ON DELETE RESTRICT"
    note ||--o{ note_tag_cross_ref : "noteId — CASCADE"
    tag ||--o{ note_tag_cross_ref : "tagId — CASCADE"

    notebook {
        INTEGER id PK
        TEXT name
    }
    note {
        INTEGER id PK
        TEXT title
        TEXT content "renamed from body in v3"
        INTEGER created_at "Instant as epoch millis, indexed"
        INTEGER pinned
        INTEGER notebookId FK "indexed"
        TEXT labels "List<String> as JSON"
        TEXT priority "enum by name, DEFAULT 'NORMAL' (v2)"
    }
    checklist {
        INTEGER id PK
        INTEGER notebookId FK
        TEXT title
    }
    tag {
        INTEGER id PK
        TEXT name "unique"
    }
    note_tag_cross_ref {
        INTEGER noteId PK, FK
        INTEGER tagId PK, FK "indexed"
    }
    contact {
        INTEGER id PK
        TEXT name
        TEXT street "@Embedded address"
        TEXT city
        TEXT work_street "@Embedded(prefix = work_)"
        TEXT work_city
    }
    user {
        INTEGER id PK
        TEXT login
        TEXT avatarUrl
    }
```

## Schema history and migrations

| Version | Change | How | Test |
|---|---|---|---|
| 1 | initial schema | — | `schemas/…/1.json` |
| 2 | `note.priority TEXT NOT NULL DEFAULT 'NORMAL'` | `MIGRATION_1_2` (SQL) | `migrate_1_to_2_keeps_rows_and_adds_default_priority` |
| 3 | rename `note.body` → `content` | `@AutoMigration(2, 3)` + `@RenameColumn` | `auto_migrate_2_to_3_renames_body_to_content` |
| 4 | drop `note.color` | `MIGRATION_3_4` (table rebuild) | `migrate_3_to_4_drops_color_and_keeps_data` |

Schemas are exported to `app/schemas/` (`ksp { arg("room.schemaLocation", …) }`) and committed with each version.

## Architecture

```
NoteScreen (Compose, NoteUi only) ─▶ NoteViewModel ─▶ NoteRepository ─▶ NoteDao ─▶ AppDatabase
                                     query ─ debounce(300) ─ flatMapLatest(search) ─ combine(sort) ─ stateIn
UsersScreen ─▶ UserRepository ─┬─▶ UserDao (the single source of truth, Flow)
                               └─▶ GitHubService (refresh → replaceAll in one transaction)
```

## Running

```
./gradlew installDebug
./gradlew test                       # 17 JVM tests (ViewModel, converters, offline-first repository)
./gradlew connectedDebugAndroidTest  # 30 instrumented tests (DAO, relations, Turbine, migrations, index plan)
```

All 47 tests pass (instrumented ones on the `Medium_Phone_API_37.0` emulator). Screenshots are in
[`screenshots/`](screenshots).
