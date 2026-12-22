# NOTES — Room (Lecture 21)

Observations for all 30 questions. Instrumented tests ran on the `Medium_Phone_API_37.0` emulator (API 37);
the values below are copied from their output. Errors were produced on purpose and then reverted.
Paths are relative to `app/src/`.

---

## Section 1 — Entities, DAOs and the database

### Q1 — Why Room instead of `SQLiteOpenHelper`
Three building blocks:
- **Entity** (`@Entity` data class) — describes one table: columns, primary key, indices, foreign keys.
- **DAO** (`@Dao` interface) — the queries; Room generates the implementation (`NoteDao_Impl`).
- **Database** (`@Database` abstract class) — lists entities and version, opens the file, hands out DAOs.

What Room checks or generates that raw SQLite leaves to runtime: (1) every `@Query` is parsed against the schema at
build time — wrong table/column names fail the build; (2) the query result is checked against the return type (columns
↔ fields); (3) the cursor-to-object and object-to-`ContentValues` mapping code is generated; (4) unsupported field types
are rejected unless a `TypeConverter` exists; (5) observable queries (`Flow`/`LiveData`) and invalidation are generated;
(6) the schema is exported and checked against migrations; (7) DB access on the main thread is refused.
"Verified at compile time" means a typo such as `SELECT * FROM notes` (instead of `note`) stops the **build** with an
error pointing at that DAO method, instead of crashing on a user's phone when the query first runs.

### Q2 — KSP and the generated code
`gradle/libs.versions.toml` + `app/build.gradle.kts`: `implementation(libs.androidx.room.runtime)`,
`implementation(libs.androidx.room.ktx)`, `ksp(libs.androidx.room.compiler)`. Generated files:
`app/build/generated/ksp/debug/kotlin/uz/ttpu/roomnotes/data/local/NoteDao_Impl.kt` and `AppDatabase_Impl.kt`.
Room 2.8 generates **Kotlin**; the insert adapter and method:
```kotlin
this.__insertAdapterOfNote = object : EntityInsertAdapter<Note>() {
  protected override fun createQuery(): String = "INSERT OR ABORT INTO `note` (`id`,`title`,`content`,`created_at`,`pinned`,`notebookId`,`labels`,`priority`) VALUES (nullif(?, 0),?,?,?,?,?,?,?)"

  protected override fun bind(statement: SQLiteStatement, entity: Note) {
    statement.bindLong(1, entity.id)
    statement.bindText(2, entity.title)
    statement.bindText(3, entity.content)
    val _tmp: Long? = __converters.instantToLong(entity.createdAt)
    if (_tmp == null) statement.bindNull(4) else statement.bindLong(4, _tmp)
    val _tmp_1: Int = if (entity.pinned) 1 else 0
    statement.bindLong(5, _tmp_1.toLong())
    statement.bindLong(6, entity.notebookId)
    statement.bindText(7, __converters.listToJson(entity.labels))
    statement.bindText(8, __converters.priorityToString(entity.priority))
  }
}

public override suspend fun insert(note: Note): Long = performSuspending(__db, false, true) { _connection ->
  __insertAdapterOfNote.insertAndReturnId(_connection, note)
}
```
(`nullif(?, 0)` is how `autoGenerate = true` works: an id of 0 becomes NULL and SQLite assigns the next id.)
**KSP over KAPT:** KSP reads Kotlin symbols directly instead of first generating Java stubs for every class, so it
is up to about twice as fast and understands Kotlin types (nullability, `suspend`, default values); KAPT is in
maintenance mode and Room can only generate Kotlin code with KSP.

### Q3 — The `Note` entity
`main/java/uz/ttpu/roomnotes/data/local/Entities.kt`: `@PrimaryKey(autoGenerate = true) id`, `title`, `content`
(the sheet's `body`, renamed in Q25), `@ColumnInfo(name = "created_at") createdAt: Instant`, `pinned`,
`indices = [Index("created_at"), Index("notebookId")]` and `@Ignore var isSelected` in the class body.

Three notes added on the emulator (`screenshots/q03-three-notes.png`). The Database Inspector is a window of the
Android Studio GUI, so instead of its screenshot I pulled the app's database from the device
(`adb exec-out run-as uz.ttpu.roomnotes cat databases/notes.db`) and read it with SQLite — the same information:
```
PRAGMA table_info(note):
   id INTEGER NOT NULL
   title TEXT NOT NULL
   content TEXT NOT NULL
   created_at INTEGER NOT NULL
   pinned INTEGER NOT NULL
   notebookId INTEGER NOT NULL
   labels TEXT NOT NULL
   priority TEXT NOT NULL default='NORMAL'
indices: ['index_note_notebookId', 'index_note_created_at']
  row: (1, 'Buy bread', '', 1796414736737, 0, 1, '[]', 'NORMAL')
  row: (2, 'Salom dunyo', '', 1796414751231, 0, 1, '[]', 'NORMAL')
  row: (3, 'Call mom', '', 1796414787621, 0, 1, '[]', 'NORMAL')
```
The column is `created_at`, the index `index_note_created_at` exists, and there is **no** `isSelected` column.

### Q4 — DAO return values
`androidTest/.../NoteDaoTest.return_values_of_insert_update_delete`:
```
Q4 insert -> 1, insertAll -> [2, 3], update -> 1, update(missing) -> 0, delete -> 1, deleteById(missing) -> 0
Q4 duplicate primary key -> android.database.sqlite.SQLiteConstraintException: UNIQUE constraint failed: note.id (code 1555 SQLITE_CONSTRAINT_PRIMARYKEY)
```
- `insert` returns the new **row id**, `insertAll` a list of ids; `update`/`delete` return the **number of rows**.
- For a row that does not exist, `update` and `delete` return **0** — no exception.
- `@Insert` with the default strategy (`ABORT`) throws **`SQLiteConstraintException`** for a duplicate primary key.

### Q5 — Three compile-time errors
1. **Column that does not exist** (`SELECT nonexistent FROM note`):
   `There is a problem with the query: [SQLITE_ERROR] SQL error or missing database (no such column: nonexistent)`
   → the text in parentheses names the bad column; the error is reported on the DAO method.
2. **Return type Room cannot map** (a data class `Wrong(val foo: String)` returned from `SELECT * FROM note`):
   `The columns returned by the query does not have the properties [foo] in uz.ttpu.roomnotes.data.local.Wrong even though they are annotated as non-null or primitive. Columns returned by the query: [...]`
   (and, for a type with no usable constructor, `Not sure how to convert the query result to this function's return type`)
   → the two bracketed lists show which property has no column: rename the property, add `@ColumnInfo` or alias the column (`AS foo`).
3. **Field type Room cannot store** — with `java.util.UUID` there was **no** error: Room 2.8 stores `UUID` natively
   (as a BLOB). With a field type Room has no mapping for:
   `Cannot figure out how to save this property into database. You can consider adding a type converter for it.`
   → the error names the property and tells you the fix: a `@TypeConverter`.

---

## Section 2 — Queries, threads and converters

### Q6 — Queries and `LIKE` with Latin and Cyrillic
`NoteDao`: `observeAll()` (`ORDER BY created_at DESC`), `observeById(id)`, `search(q)`
(`WHERE title LIKE '%' || :q || '%'`), `count()`, `createdAfter(ts)`. Test `QueryAndThreadTest`:
```
Q6 LIKE 'salom' -> [Salom] | 'привет' -> [привет, Привет] | 'Привет' -> [привет, Привет]
```
- Latin: case-insensitive (`salom` finds `Salom`) — SQLite's built-in `LIKE` folds ASCII.
- Cyrillic: **also** case-insensitive **on this device**. Plain SQLite only folds ASCII; Android builds its SQLite
  with ICU, which makes `LIKE` Unicode-aware. My first test assumed the plain-SQLite behaviour and failed on the
  emulator — it now asserts what the device does.
- What to do: the behaviour depends on the SQLite build, so do not rely on it. Store a normalised copy
  (`title_search = title.lowercase(Locale.ROOT)`) and search with a lowercased argument, or use an FTS4 table
  (`@Fts4`) with the `unicode61` tokenizer for real full-text search.

### Q7 — Threads per return type
| DAO function | Thread Room uses | From main thread? | If you break the rule |
|---|---|---|---|
| `suspend fun getAll(): List<Note>` | Room's query executor (background) | **yes** — it suspends, does not block | — |
| `fun observeAll(): Flow<List<Note>>` | background; collected on any dispatcher | **yes** (creating/collecting is safe) | — |
| `fun getAllBlocking(): List<Note>` | the **calling** thread | **no** | `IllegalStateException: Cannot access database on the main thread since it may potentially lock the UI for a long period of time.` |
| `fun count(): LiveData<Int>` | background (arch executor) | **yes** | — |

A `Flow`/`LiveData` function returns immediately — it only builds a description of the query; the work happens later
in the collector/observer on a background executor, so nothing needs to suspend. Room can re-notify after every write
because the generated code registers an **InvalidationTracker** observer on the tables the query reads; SQLite
triggers mark those tables as changed on each write in a transaction, and Room re-runs the query and emits the new
result.

### Q8 — Proving the main-thread rule
Debug tab → **getAllBlocking() on main thread** (`ui/debug/DebugScreen.kt`) and test
`QueryAndThreadTest.blocking_query_on_main_thread_throws`:
```
Q8 main thread -> java.lang.IllegalStateException: Cannot access database on the main thread since it may potentially lock the UI for a long period of time.
```
With `allowMainThreadQueries()` the same call succeeds (`allow_main_thread_queries_disables_the_check`). The option
exists for **tests** (in-memory databases in instrumented tests, quick prototypes) where blocking does not matter.
In production it would freeze the UI on every query (jank, and ANRs on a slow device or a big table). The suspend
version called from `viewModelScope.launch` (Main dispatcher) works — button *suspend getAll() from viewModelScope*
and test `suspend_query_can_be_called_from_the_main_dispatcher`: Room moves the work to its executor.

### Q9 — Type converters
`data/local/Converters.kt`, registered with `@TypeConverters(Converters::class)` on `AppDatabase`: `Instant ↔ Long`
(epoch millis), `List<String> ↔ JSON` with `kotlinx.serialization`, `Priority ↔ String` (by name).
JVM tests `test/.../ConvertersTest.kt` (7, passing): empty list, tag with a comma (`"a,b"`), tag with a quote
(`"say \"hi\""`), Cyrillic tags, `null` instant, millisecond precision, priority by name.
Comma-joining would split `"a,b"` into two tags; JSON escapes commas and quotes.
**Enum by name, not ordinal:** the ordinal is the position in the enum declaration. Adding a constant in the middle
or reordering (`LOW, NORMAL, HIGH` → `LOW, MEDIUM, NORMAL, HIGH`) silently changes the meaning of every stored row
(old `1` = NORMAL would now read MEDIUM). The name survives reordering and additions, and a rename fails loudly
(`valueOf` throws) instead of corrupting data.

### Q10 — `@Embedded`
`Contact` with `@Embedded address: Address(street, city)` and a second `@Embedded workAddress: Address`:
```
Multiple properties have the same columnName: street. Property names: address > street, workAddress > street.
```
(plus `Property has non-unique column name` and SQLite's `duplicate column name: street`).
Fixed with `@Embedded(prefix = "work_")`; columns read on the device (`RelationsAndConstraintsTest`):
```
Q10 contact columns -> [id, name, street, city, work_street, work_city]
```
**Rule:** use `@Embedded` for a small value object that belongs to exactly one row and is always loaded with it
(address, money = amount + currency). Use a **separate table** when the thing has its own identity, can be shared by
several rows, appears a variable number of times (a list), or is queried on its own.

---

## Section 3 — ViewModel, Flow and Compose

### Q11 — Factory vs building by hand
`NoteViewModel.Factory` (`viewModelFactory { initializer { … DatabaseProvider.get(app).noteDao() … } }`) and the
`VmIdentity` log in `ui/notes/NoteScreen.kt`. Rotated portrait → landscape → portrait:

| Built how | hashCode in Logcat |
|---|---|
| By hand: `remember { NoteViewModel(RoomNoteRepository(dao)) }` | `249569599` → `242759633` → `266774076` — **new object every rotation**, typed text and search state lost |
| `viewModel(factory = NoteViewModel.Factory)` | `88705548` → `88705548` → `88705548` — **same object**, state kept |

`remember` lives only as long as the composition, which is destroyed with the activity on rotation; the factory puts
the ViewModel into the activity's `ViewModelStore`, which survives configuration changes.

### Q12 — `NoteScreen` and validation
`ui/notes/NoteScreen.kt` (input fields, Add, list, delete, pin) only reads state and calls ViewModel functions.
Validation in `NoteViewModel.addNote`: blank → error, trimmed, max 100 characters. JVM tests with a fake repository
(`test/.../FakeNoteRepository.kt`, an in-memory `MutableStateFlow`): `blank_title_is_rejected`, `title_is_trimmed`,
`title_longer_than_100_is_rejected_and_exactly_100_is_accepted` — pass with `./gradlew test`.

### Q13 — `stateIn` and collecting
`stateIn(scope, started, initialValue)`:
- `viewModelScope` — the coroutine that runs the upstream `Flow`; cancelled when the ViewModel is cleared.
- `SharingStarted.WhileSubscribed(5_000)` — start the Room query when the first collector appears; stop it 5 s after
  the last collector leaves.
- `emptyList()` — the value the UI sees before the first emission (the `StateFlow` must always have a value).

**Why 5 000 ms:** during a **rotation** the UI unsubscribes and re-subscribes within well under a second, so the query
keeps running and the new UI gets the current list instantly (no reload, no flash of the empty list). When the app goes
to the **background** for longer than 5 s, the query stops, so Room does no work and holds no observer for an invisible
screen. With `Eagerly` the query starts immediately and runs until the ViewModel is cleared — even while the app is in
the background — wasting work on every database write.

`collectAsState()` collects as long as the composable is in the composition, including when the app is in the
background (the activity is stopped but not destroyed). `collectAsStateWithLifecycle()` collects only while the
lifecycle is at least `STARTED`; in the background it stops collecting, which also lets `WhileSubscribed` stop the
upstream query.

### Q14 — Debounce and the query log
`NoteViewModel.notes`: `searchQuery → debounce(300) → distinctUntilChanged → flatMapLatest { repository.search(it) } →
combine(sortOrder) → stateIn`. `DatabaseProvider` installs `setQueryCallback` in debug builds (tag `RoomSQL`).
Typed `salom` in the search field in one burst (`adb shell input text salom`):

**With `debounce(300)` — 1 query:**
```
SELECT * FROM note WHERE title LIKE '%' || ? || '%' ORDER BY created_at DESC | args=[salom]
```
**Without debounce (`SEARCH_DEBOUNCE_MS = 0`) — 4 queries:**
```
SELECT * FROM note WHERE title LIKE '%' || ? || '%' ORDER BY created_at DESC | args=[s]
SELECT * FROM note WHERE title LIKE '%' || ? || '%' ORDER BY created_at DESC | args=[sa]
SELECT * FROM note WHERE title LIKE '%' || ? || '%' ORDER BY created_at DESC | args=[salo]
SELECT * FROM note WHERE title LIKE '%' || ? || '%' ORDER BY created_at DESC | args=[salom]
```
(Not 5: `sal` was overwritten in the `StateFlow` before the collector ran, and `flatMapLatest` cancels a search that is
already obsolete.) The JVM test `typing_quickly_runs_one_search` checks the same with virtual time.

### Q15 — Sort order and `NoteUi`
`SortOrder` sealed interface (`ByDate`, `ByTitle`, `PinnedFirst`), applied in the ViewModel with
`combine(notesFlow, sortOrder) { notes, order -> … }`; the screen receives `NoteUi(id, title, preview, dateText, pinned)`
only. `ByDate` = newest first, `ByTitle` = case-insensitive A–Z (a stable sort, so the two notes with the same
title keep their newest-first order), `PinnedFirst` = pinned, then newest. Test `the_three_sort_orders` uses five fake
notes, two with the same title, and checks all three orderings.

---

## Section 4 — Relations and constraints

### Q16 — Notebook → notes
`Notebook(id, name)`; `Note.notebookId` with `ForeignKey(onDelete = CASCADE)` and `Index("notebookId")`;
`NotebookWithNotes(@Embedded notebook, @Relation(parentColumn = "id", entityColumn = "notebookId") notes)`;
`NotebookDao.observeNotebooksWithNotes(): Flow<List<NotebookWithNotes>>` with `@Transaction @Query`.
Shown in the **Notebooks** tab (`screenshots/q16-notebooks-with-notes.png`).
`@Transaction` is needed because Room loads a relation with **two** queries (notebooks, then the notes of those
notebooks). Without a transaction another write could happen between them, and the result would mix two states of the
database (a note pointing to a notebook that was not loaded, or a missing note).

### Q17 — Foreign key actions
When the parent row is deleted:
- `CASCADE` — the child rows are deleted too.
- `RESTRICT` — the delete fails immediately (even inside a transaction) while children exist.
- `SET_NULL` — the child's foreign key column becomes `NULL` (it must be nullable).
- `NO_ACTION` (default) — nothing at the statement; the constraint is checked at the end of the transaction, so the
  delete fails then unless the children were fixed meanwhile.

SQLite **ignores** foreign keys unless `PRAGMA foreign_keys = ON` is set on each connection — Room does this for
every database that declares foreign keys. The build warning *"notebookId column references a foreign key but it is
not part of an index"* means every parent delete/update makes SQLite **scan the whole child table** to find children;
an index on the child column turns that into a fast lookup.

### Q18 — Constraint tests
`androidTest/.../RelationsAndConstraintsTest.kt` (in-memory database):
```
Q18 missing parent -> android.database.sqlite.SQLiteConstraintException: FOREIGN KEY constraint failed (code 787 SQLITE_CONSTRAINT_FOREIGNKEY)
Q18 RESTRICT -> android.database.sqlite.SQLiteConstraintException: FOREIGN KEY constraint failed (code 1811 SQLITE_CONSTRAINT_TRIGGER)
```
plus `deleting_a_notebook_deletes_its_notes` (cascade). Both failures are `assertFailsWith<SQLiteConstraintException>`.

### Q19 — `REPLACE` vs `@Upsert`
Notebook with three notes, then the same notebook inserted again:
```
Q19 notes after REPLACE -> 0, after @Upsert -> 3
```
`REPLACE` resolves the primary-key conflict by **deleting** the old row and inserting a new one; the delete fires
`ON DELETE CASCADE`, so all three notes vanished. `@Upsert` tries an insert and, on conflict, runs an **UPDATE** of the
existing row — the row is never deleted, so nothing cascades.

### Q20 — Many-to-many
`Tag`, `NoteTagCrossRef(noteId, tagId)` with `primaryKeys = ["noteId", "tagId"]`, an index on `tagId` and foreign keys;
`NoteWithTags` and `TagWithNotes` with `@Relation(associateBy = Junction(NoteTagCrossRef::class))`.
Debug tab → *Seed notes and tags* (`screenshots/q20-many-to-many.png`):
```
Tags of each note:
  Shopping list: personal-922, todo-634
  Trip to Samarkand: todo-634, travel-354
Notes of each tag:
  personal-922: Shopping list
  todo-634: Shopping list, Trip to Samarkand
  travel-354: Trip to Samarkand
```
(test `note_tag_many_to_many` checks both directions.)

---

## Section 5 — Indexes and migrations

### Q21 — Does the index get used?
`androidTest/.../IndexPlanTest.kt` seeds **50 000** notes, runs `EXPLAIN QUERY PLAN SELECT * FROM note WHERE created_at > ?`
on a table without and with the index, and times the query:
```
Q21 plan WITHOUT index -> SCAN note (2 ms)
Q21 plan WITH index    -> SEARCH note USING INDEX index_note_created_at (created_at>?) (0 ms)
```
`SCAN` reads every row; `SEARCH … USING INDEX` jumps to the first matching key. (I ran the plan in a test instead of
the Database Inspector GUI.)

### Q22 — How Room decides it needs a migration
Room stores the schema's **identity hash** and the database **version** in the file (`room_master_table` and
`PRAGMA user_version`). On open it compares them with the compiled `@Database(version = …)`: a higher version means
"migrate"; the same version with a different hash means the schema changed without a version bump → crash
(*Room cannot verify the data integrity*). Renaming one column changes the hash, so a user's phone with the old file
needs a migration from the old version or the app crashes on first database access.

`exportSchema = true` + `room.schemaLocation` writes `schemas/<version>.json` at every build: the schema history, which
you commit. It is what `@AutoMigration` diffs to generate a migration and what `MigrationTestHelper` uses to create an
old database and validate the migrated one.

Options when the schema changes: a hand-written `Migration(from, to)` (any change, full control);
`@AutoMigration(from, to, spec)` (Room generates it from the two JSON files; renames/deletes need a spec);
`fallbackToDestructiveMigration()` (drop and recreate — **all data lost**). The last is acceptable in a **debug build
only**: during development there is no user data to protect, but in production it silently deletes users' notes.

### Q23 — Schema history
`app/build.gradle.kts`: `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`. `1.json` and `2.json` were
committed in separate commits. `diff 1.json 2.json` — every changed line:
```
<     "version": 1,
<     "identityHash": "268137c8d3f6f832b35af24eb304b3be",
>     "version": 2,
>     "identityHash": "00c3e5979d88323d57da75785f35f707",

note.createSql: … `color` INTEGER NOT NULL, FOREIGN KEY(…
            →   … `color` INTEGER NOT NULL, `priority` TEXT NOT NULL DEFAULT 'NORMAL', FOREIGN KEY(…

+ a new field entry:
>           {
>             "fieldPath": "priority",
>             "columnName": "priority",
>             "affinity": "TEXT",
>             "notNull": true,
>             "defaultValue": "'NORMAL'"
>           },

setupQueries:
<   INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '268137c8d3f6f832b35af24eb304b3be')
>   INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '00c3e5979d88323d57da75785f35f707')
```

### Q24 — `MIGRATION_1_2` and its test
`data/local/Migrations.kt`:
```kotlin
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `note` ADD COLUMN `priority` TEXT NOT NULL DEFAULT 'NORMAL'")
    }
}
```
`androidTest/.../MigrationTest.migrate_1_to_2_keeps_rows_and_adds_default_priority` creates version 1 with two rows,
runs `runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)` (validates against `2.json`) and asserts both rows
have `priority = 'NORMAL'`. Passes.

Broken on purpose — `ADD COLUMN priority TEXT` (no `NOT NULL DEFAULT`):
```
java.lang.IllegalStateException: Migration didn't properly handle:  note
Expected: … Column { name = 'priority', type = 'TEXT', affinity = '2', notNull = 'true',  primaryKeyPosition = '0', defaultValue = ''NORMAL'' }
Found:    … Column { name = 'priority', type = 'TEXT', affinity = '2', notNull = 'false', primaryKeyPosition = '0', defaultValue = 'undefined' }
```
The test compares the real table with the exported schema, so even a migration that "runs fine" fails if the column
is not exactly what the entity says.

### Q25 — Rename with `@AutoMigration`, drop with a table rebuild
- **v3** `AutoMigration(from = 2, to = 3, spec = RenameBodyToContent::class)` with
  `@RenameColumn(tableName = "note", fromColumnName = "body", toColumnName = "content")`.
- **v4** removes `color` with `MIGRATION_3_4`: `CREATE TABLE note_new (…)`, `INSERT INTO note_new SELECT … FROM note`,
  `DROP TABLE note`, `ALTER TABLE note_new RENAME TO note`, recreate the indices.

Verified with `MigrationTestHelper` (`auto_migrate_2_to_3_renames_body_to_content`, `migrate_3_to_4_drops_color_and_keeps_data`)
and through the real builder from 1 to 4:
```
Q25 note columns after v4 -> [id, title, content, created_at, pinned, notebookId, labels, priority]
Q25 after 1 -> 4: [Second/two/NORMAL, First/one/NORMAL]
```
A device with **version-2 data** and an app at version 4 (tests `shipping_without_a_migration_crashes_on_open`,
`destructive_fallback_opens_but_loses_the_data`):
```
Q25 no migration -> java.lang.IllegalStateException: A migration from 2 to 4 was required but not found. Please provide the necessary Migration path via RoomDatabase.Builder.addMigration(...) or allow for destructive migrations via one of the RoomDatabase.Builder.fallbackToDestructiveMigration* functions.
Q25 destructive fallback -> notes after open: 0
```
Without a migration the app crashes on its first query; with the destructive fallback it opens, but the user's notes
are gone. That is why, in `DatabaseProvider`, `fallbackToDestructiveMigration` appears only inside the
`if (BuildConfig.DEBUG)` block (left commented out, so even debug builds keep their data unless you opt in).

---

## Section 6 — Testing, offline-first and capstone

### Q26 — In-memory DAO tests
`androidTest/.../DbTestBase.kt`: `@Before` builds `Room.inMemoryDatabaseBuilder(…).allowMainThreadQueries().build()`,
`@After` closes it, so every test has a fresh database. `NoteDaoTest`: `insert_and_read`, `update_changes_the_row`,
`delete_removes_the_row`, `observe_all_is_ordered_newest_first`, `search_finds_substring_in_title`,
`upsert_inserts_then_updates` (+ Q4 return values, duplicate key, `created_after`):
```
Q26 upsert -> insert returned 1, update returned -1
```
(`@Upsert` returns the new row id when it inserts and `-1` when it updates.)

### Q27 — Turbine
`androidTest/.../FlowTurbineTest.kt`: (1) `emits_empty_then_the_inserted_note`, (2) `updating_a_note_emits_a_new_list`,
(3) `writing_to_another_table_does_not_emit` — inserts a `Contact` and calls `expectNoEvents()` on the notes flow
(again after 300 ms, to give the invalidation tracker time to fire).
Test 3 passes because Room's invalidation is **per table**: the generated `Flow` observes only `note`, and a write to
`contact` does not invalidate it. A plain `Flow` with a custom invalidate approach (e.g. a single `MutableSharedFlow` that
every repository write pokes, then re-runs every query) does not know which tables changed, so the notes flow would
re-query and emit again (the same list) after the contact write, and `expectNoEvents()` would fail.

### Q28 — JVM tests for the repository and ViewModel
`NoteRepository` (interface) over `NoteDao` (`RoomNoteRepository`) and `test/.../FakeNoteRepository.kt`.
`NoteViewModelTest` uses `runTest` and `MainDispatcherRule` (`Dispatchers.setMain(StandardTestDispatcher())`):
loading, adding and deleting, the three validation rules, debounce and sort order. `./gradlew test` needs no device.

### Q29 — Offline-first users
`UserEntity` table; `UserRepository.users: Flow<List<User>>` reads **only** from Room; `refresh()` fetches with Retrofit
and calls `UserDao.replaceAll(users)` — a `@Transaction` (delete + insert, so readers never see an empty table).
MockWebServer tests (`test/.../UserRepositoryTest.kt`): `first_launch_fetches_and_stores`,
`second_launch_with_server_down_shows_cache`, `refresh_with_404_leaves_cache_unchanged` — all pass. The **Users** tab
shows the cached list and a message when the refresh fails.

### Q30 — Capstone checklist
| Requirement | Where |
|---|---|
| Notebooks and notes with cascade | `Entities.kt`, Notebooks tab |
| Search with debounce, sort order | `NoteViewModel`, Notes tab |
| Tags (many-to-many) | `Tag`, `NoteTagCrossRef`, Debug tab |
| Exported schemas | `app/schemas/uz.ttpu.roomnotes.data.local.AppDatabase/1–4.json` |
| ≥ 2 migrations with tests | `MIGRATION_1_2`, `AutoMigration(2,3)`, `MIGRATION_3_4` — `MigrationTest` (6 tests) |
| In-memory DAO tests, Turbine tests | `NoteDaoTest`, `QueryAndThreadTest`, `RelationsAndConstraintsTest`, `FlowTurbineTest`, `IndexPlanTest` |
| JVM ViewModel tests | `NoteViewModelTest`, `ConvertersTest`, `UserRepositoryTest` |
| Totals | **17 JVM + 30 instrumented tests, all passing** |
| README with ER diagram | [README.md](README.md) |
