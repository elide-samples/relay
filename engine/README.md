# Relay engine

`RelayEngine.open(directory)` opens `relay.db` in that directory. The Kotlin wrapper calls the Rust store through bindings generated from [`native/relay_engine.seam`](native/relay_engine.seam). Each request runs in one SQLite transaction.

From `engine/`:

```sh
elide build             # Generate bindings and package the host native library in the engine JAR
elide build cargo-test  # Run Rust store tests, including migration tests
elide test              # Exercise the Kotlin wrapper against the native library
```

## Code layout

[`store.rs`](native/src/store.rs) opens the database, dispatches each request to one of the modules below and commits or rolls back its transaction.

| Module | Handles |
|---|---|
| [`users.rs`](native/src/store/users.rs) | Registration, authentication and profile edits |
| [`rooms.rs`](native/src/store/rooms.rs) | Membership, owner checks, room listings and previews |
| [`messages.rs`](native/src/store/messages.rs) | Posting, history and read positions |
| [`photos.rs`](native/src/store/photos.rs) | Photo uploads. The image is inserted and posted as a message in the same transaction, through the code in `messages.rs`. |
| [`stats.rs`](native/src/store/stats.rs) | Current room count and the lifetime message and upload totals |
| [`ids.rs`](native/src/store/ids.rs) | PIN allocation, tokens and media IDs |

## Changing the schema

[`Store::open`](native/src/store.rs) runs [`schema.sql`](native/src/store/schema.sql) on every open, then adds any missing columns listed in `MIGRATIONS`. To add a column to an existing table, put it in the `CREATE TABLE` statement and also add a `MIGRATIONS` entry, because `CREATE TABLE IF NOT EXISTS` leaves existing tables as they are. Backfills in `schema.sql` run on every open too, so write them in a way that a second run doesn't overwrite live data.

Use the [legacy SQL fixtures](native/src/store/fixtures/) to construct an old database in [`store/tests.rs`](native/src/store/tests.rs). Check the migrated values after the first open and again after reopening.
