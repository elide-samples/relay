PRAGMA journal_mode=WAL;
PRAGMA foreign_keys=ON;

CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  token TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  portrait TEXT NOT NULL DEFAULT 'gem'
);

CREATE TABLE IF NOT EXISTS rooms (
  pin TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  last_seq INTEGER NOT NULL DEFAULT 0,
  activity_at INTEGER NOT NULL,
  picture TEXT NOT NULL DEFAULT 'leaf'
);

CREATE TABLE IF NOT EXISTS members (
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id),
  joined_at INTEGER NOT NULL,
  read_seq INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (pin, user_id)
);

CREATE TABLE IF NOT EXISTS messages (
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  seq INTEGER NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(id),
  sent_at INTEGER NOT NULL,
  text TEXT NOT NULL,
  media_id TEXT,
  PRIMARY KEY (pin, seq)
);

CREATE TABLE IF NOT EXISTS media (
  id TEXT PRIMARY KEY,
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  content INTEGER NOT NULL,
  width INTEGER NOT NULL,
  height INTEGER NOT NULL,
  bytes BLOB NOT NULL
);

-- Lifetime counters for messages sent and photo bytes stored. Deleting a room doesn't lower them.
CREATE TABLE IF NOT EXISTS totals (
  name TEXT PRIMARY KEY,
  value INTEGER NOT NULL
);

-- Databases created before 'mediaBytes' existed get it seeded from the photos they still hold.
INSERT OR IGNORE INTO totals (name, value)
SELECT 'mediaBytes', coalesce(sum(length(bytes)), 0) FROM media;

DROP TABLE IF EXISTS activity;
